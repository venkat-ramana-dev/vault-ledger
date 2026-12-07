package dev.venkat.vault_ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.venkat.vault_ledger.dto.ReversalResponseDto;
import dev.venkat.vault_ledger.entity.IdempotencyRecord;
import dev.venkat.vault_ledger.entity.TransactionEntry;
import dev.venkat.vault_ledger.entity.TransactionHeader;
import dev.venkat.vault_ledger.entity.TransactionReversal;
import dev.venkat.vault_ledger.entity.User;
import dev.venkat.vault_ledger.enums.AccountStatus;
import dev.venkat.vault_ledger.enums.EntryDirection;
import dev.venkat.vault_ledger.enums.IdempotencyOperation;
import dev.venkat.vault_ledger.enums.ReversalStatus;
import dev.venkat.vault_ledger.enums.TransactionType;
import dev.venkat.vault_ledger.exception.*;
import dev.venkat.vault_ledger.repository.TransactionEntryRepository;
import dev.venkat.vault_ledger.repository.TransactionHeaderRepository;
import dev.venkat.vault_ledger.repository.TransactionReversalRepository;
import dev.venkat.vault_ledger.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionReversalService {

    private static final Duration APPROVAL_WINDOW = Duration.ofHours(24);

    private final TransactionHeaderRepository transactionHeaderRepository;
    private final TransactionEntryRepository transactionEntryRepository;
    private final TransactionReversalRepository transactionReversalRepository;
    private final UserRepository userRepository;
    private final SecurityService securityService;
    private final TransactionService transactionService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    /**
     * Initiates a recipient-approved transfer reversal request for the given
     * original transfer.
     * Only the original sender (DEBIT entry owner) may initiate, and only while no
     * active or
     * already-approved reversal exists for that transfer.
     */
    @Transactional

    public ReversalResponseDto initiateReversal(UUID originalTransactionId, String idempotencyKey) {
        IdempotencyRecord idempotencyRecord = idempotencyService.claimOrGetExisting(
                idempotencyKey,
                IdempotencyOperation.REVERSAL_REQUEST,
                originalTransactionId.toString());
        if (idempotencyRecord.getResponseStatus() != null) {
            return deserialize(idempotencyRecord.getResponseBody());
        }

        User currentUser = getCurrentUser();

        TransactionHeader originalHeader = transactionHeaderRepository.findByReferenceId(originalTransactionId)
                .orElseThrow(() -> new TransactionNotFoundException(
                        "Transaction not found: " + originalTransactionId));

        TransferEntries entries = resolveTransferEntries(originalHeader.getId());

        if (!entries.debitEntry().getAccount().getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedTransactionAccessException(
                    "Only the original sender can initiate a reversal for a transaction.");
        }

        if (originalHeader.getTransactionType() != TransactionType.TRANSFER) {
            throw new InvalidReversalException("Only TRANSFER transactions can be reversed.");
        }

        if (entries.debitEntry().getAccount().getAccountStatus() == AccountStatus.CLOSED) {
            throw new AccountClosedException(
                    "Account is closed: " + entries.debitEntry().getAccount().getAccountNumber());
        }

        Instant now = Instant.now();

        transactionReversalRepository
                .findTopByOriginalTransactionIdOrderByRequestedAtDesc(originalHeader.getId())
                .ifPresent(existing -> {
                    if (existing.getStatus() == ReversalStatus.APPROVED) {
                        throw new ReversalConflictException("Transaction has already been reversed.");
                    }
                    if (existing.getStatus() == ReversalStatus.PENDING) {
                        if (now.isAfter(existing.getExpiresAt())) {
                            existing.setStatus(ReversalStatus.EXPIRED);
                            transactionReversalRepository.saveAndFlush(existing);
                        } else {
                            throw new ReversalConflictException(
                                    "A pending reversal request already exists for this transaction.");
                        }
                    }
                });

        TransactionReversal transactionReversal = TransactionReversal.builder()
                .referenceId(UUID.randomUUID())
                .originalTransaction(originalHeader)
                .requestedBy(currentUser)
                .status(ReversalStatus.PENDING)
                .requestedAt(now)
                .expiresAt(now.plus(APPROVAL_WINDOW))
                .build();

        TransactionReversal savedTransactionReversal = transactionReversalRepository.save(transactionReversal);
        log.info("Reversal request {} initiated by {} for transaction {}",
                savedTransactionReversal.getReferenceId(), currentUser.getUsername(), originalTransactionId);

        ReversalResponseDto response = toReversalResponseDto(
                savedTransactionReversal, entries, savedTransactionReversal.getStatus());

        idempotencyService.saveResponse(
                idempotencyRecord,
                HttpStatus.CREATED.value(),
                response,
                null,
                savedTransactionReversal.getReferenceId());

        return response;
    }

    /**
     * Approves a pending reversal request and synchronously posts the compensating
     * double-entry
     * transaction within the same database transaction.
     */
    @Transactional(noRollbackFor = ReversalExpiredException.class)

    public ReversalResponseDto approveReversal(UUID reversalId, String idempotencyKey) {
        IdempotencyRecord idempotencyRecord = idempotencyService.claimOrGetExisting(
                idempotencyKey,
                IdempotencyOperation.REVERSAL_APPROVAL,
                reversalId.toString());
        if (idempotencyRecord.getResponseStatus() != null) {
            return deserialize(idempotencyRecord.getResponseBody());
        }

        User currentUser = getCurrentUser();

        TransactionReversal reversal = transactionReversalRepository.findByReferenceIdForUpdate(reversalId)
                .orElseThrow(() -> new ReversalNotFoundException("Reversal request not found: " + reversalId));

        TransactionHeader originalHeader = reversal.getOriginalTransaction();

        TransferEntries entries = resolveTransferEntries(originalHeader.getId());

        if (!entries.creditEntry().getAccount().getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedTransactionAccessException(
                    "Only the original recipient can approve this request.");
        }

        if (originalHeader.getTransactionType() != TransactionType.TRANSFER) {
            throw new InvalidReversalException("Only TRANSFER transactions can be reversed.");
        }

        if (reversal.getStatus() == ReversalStatus.APPROVED) {
            throw new ReversalConflictException("Reversal request has already been approved.");
        }
        if (reversal.getStatus() == ReversalStatus.EXPIRED) {
            idempotencyService.deleteClaim(idempotencyRecord);
            throw new ReversalExpiredException("Reversal request has expired.");
        }

        Instant now = Instant.now();
        if (now.isAfter(reversal.getExpiresAt())) {
            reversal.setStatus(ReversalStatus.EXPIRED);
            transactionReversalRepository.save(reversal);
            idempotencyService.deleteClaim(idempotencyRecord);
            throw new ReversalExpiredException("Reversal request has expired.");
        }

        TransactionHeader reversalHeader = transactionService.reverseTransfer(
                entries.creditEntry().getAccount().getAccountNumber(),
                entries.debitEntry().getAccount().getAccountNumber(),
                entries.debitEntry().getAmount(),
                originalHeader);

        reversal.setStatus(ReversalStatus.APPROVED);
        reversal.setRespondedBy(currentUser);
        reversal.setRespondedAt(now);
        reversal.setReversalTransaction(reversalHeader);

        TransactionReversal saved = transactionReversalRepository.save(reversal);
        log.info("Reversal request {} approved by {}. Reversal transaction: {}",
                saved.getReferenceId(), currentUser.getUsername(), reversalHeader.getReferenceId());

        ReversalResponseDto response = toReversalResponseDto(saved, entries, ReversalStatus.APPROVED);

        idempotencyService.saveResponse(
                idempotencyRecord,
                HttpStatus.OK.value(),
                response,
                reversalHeader.getReferenceId(),
                saved.getReferenceId());

        return response;
    }

    private ReversalResponseDto deserialize(String json) {
        try {
            return objectMapper.readValue(json, ReversalResponseDto.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize cached reversal response.", ex);
        }
    }

    @Transactional(readOnly = true)
    public ReversalResponseDto getReversal(UUID reversalId) {
        User currentUser = getCurrentUser();

        TransactionReversal reversal = transactionReversalRepository.findByReferenceId(reversalId)
                .orElseThrow(() -> new ReversalNotFoundException("Reversal request not found: " + reversalId));

        TransferEntries entries = resolveTransferEntries(reversal.getOriginalTransaction().getId());

        Long senderUserId = entries.debitEntry().getAccount().getUser().getId();
        Long recipientUserId = entries.creditEntry().getAccount().getUser().getId();
        if (!currentUser.getId().equals(senderUserId) && !currentUser.getId().equals(recipientUserId)) {
            throw new UnauthorizedTransactionAccessException(
                    "You do not have access to this reversal request.");
        }

        ReversalStatus reversalStatus = resolveEffectiveStatus(reversal);

        return toReversalResponseDto(reversal, entries, reversalStatus);
    }

    private ReversalStatus resolveEffectiveStatus(TransactionReversal reversal) {
        if (reversal.getStatus() == ReversalStatus.PENDING && Instant.now().isAfter(reversal.getExpiresAt())) {
            return ReversalStatus.EXPIRED;
        }
        return reversal.getStatus();
    }

    @Transactional(readOnly = true)
    public List<ReversalResponseDto> getPendingReversalsForRecipient() {
        String username = securityService.getCurrentUsername();
        return transactionReversalRepository
                .findPendingForRecipient(username, ReversalStatus.PENDING, Instant.now())
                .stream()
                .map(reversal -> {
                    TransferEntries entries = resolveTransferEntries(reversal.getOriginalTransaction().getId());
                    return toReversalResponseDto(reversal, entries, ReversalStatus.PENDING);
                })
                .toList();
    }

    private User getCurrentUser() {
        String username = securityService.getCurrentUsername();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedTransactionAccessException("Authenticated user not found."));
    }

    private TransferEntries resolveTransferEntries(Long originalHeaderId) {
        List<TransactionEntry> entries = transactionEntryRepository.findByTransactionHeaderId(originalHeaderId);
        TransactionEntry debitEntry = entries.stream()
                .filter(e -> e.getEntryDirection() == EntryDirection.DEBIT)
                .findFirst()
                .orElseThrow(() -> new InvalidReversalException("Original transaction is missing DEBIT entry."));

        TransactionEntry creditEntry = entries.stream()
                .filter(e -> e.getEntryDirection() == EntryDirection.CREDIT)
                .findFirst()
                .orElseThrow(() -> new InvalidReversalException("Original transaction is missing CREDIT entry."));

        return new TransferEntries(debitEntry, creditEntry);
    }

    private ReversalResponseDto toReversalResponseDto(
            TransactionReversal transactionReversal,
            TransferEntries entries,
            ReversalStatus effectiveStatus) {
        UUID reversalTxId = transactionReversal.getReversalTransaction() != null
                ? transactionReversal.getReversalTransaction().getReferenceId()
                : null;

        return ReversalResponseDto.builder()
                .reversalId(transactionReversal.getReferenceId())
                .originalTransactionId(transactionReversal.getOriginalTransaction().getReferenceId())
                .reversalTransactionId(reversalTxId)
                .fromAccountHolderName(entries.debitEntry().getAccount().getAccountHolderName())
                .toAccountHolderName(entries.creditEntry().getAccount().getAccountHolderName())
                .amount(entries.debitEntry().getAmount())
                .status(effectiveStatus)
                .requestedAt(transactionReversal.getRequestedAt())
                .expiresAt(transactionReversal.getExpiresAt())
                .respondedAt(transactionReversal.getRespondedAt())
                .build();
    }

    private record TransferEntries(TransactionEntry debitEntry, TransactionEntry creditEntry) {
    }
}

package dev.venkat.vault_ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.venkat.vault_ledger.entity.IdempotencyRecord;
import dev.venkat.vault_ledger.entity.User;
import dev.venkat.vault_ledger.enums.IdempotencyOperation;
import dev.venkat.vault_ledger.exception.IdempotencyConflictException;
import dev.venkat.vault_ledger.exception.InvalidIdempotencyKeyException;
import dev.venkat.vault_ledger.exception.UnauthorizedTransactionAccessException;
import dev.venkat.vault_ledger.repository.IdempotencyRepository;
import dev.venkat.vault_ledger.repository.TransactionHeaderRepository;
import dev.venkat.vault_ledger.repository.TransactionReversalRepository;
import dev.venkat.vault_ledger.repository.UserRepository;
import dev.venkat.vault_ledger.util.IdempotencyUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 180;
    private static final Duration RETENTION_WINDOW = Duration.ofHours(24);

    private final IdempotencyRepository idempotencyRepository;
    private final TransactionHeaderRepository transactionHeaderRepository;
    private final TransactionReversalRepository transactionReversalRepository;
    private final UserRepository userRepository;
    private final SecurityService securityService;
    private final ObjectMapper objectMapper;

    public IdempotencyRecord claimOrGetExisting(
            String idempotencyKey,
            IdempotencyOperation operation,
            String targetIdentifier,
            Object... hashParts
    ) {
        validateKey(idempotencyKey);

        User currentUser = getCurrentUser();
        String requestHash = IdempotencyUtil.hashRequest(operation, targetIdentifier, hashParts);

        Instant now = Instant.now();
        Optional<IdempotencyRecord> claimed = idempotencyRepository.claimKey(
                currentUser.getId(),
                idempotencyKey,
                operation.name(),
                requestHash,
                now,
                now.plus(RETENTION_WINDOW)
        );

        if (claimed.isPresent()) {
            return claimed.get();
        }

        IdempotencyRecord existing = idempotencyRepository
                .findByUserIdAndIdempotencyKey(currentUser.getId(), idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Idempotency record missing after conflict."));

        if (existing.getOperation() != operation || !existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(
                    "Idempotency-Key has already been used for a different request.");
        }

        return existing;
    }

    public void saveResponse(
            IdempotencyRecord record,
            int status,
            Object responseBody,
            UUID transactionHeaderRefId,
            UUID transactionReversalRefId
    ) {
        record.setResponseStatus(status);
        record.setResponseBody(serialize(responseBody));

        if (transactionHeaderRefId != null) {
            transactionHeaderRepository.findByReferenceId(transactionHeaderRefId)
                    .ifPresent(record::setTransactionHeader);
        }
        if (transactionReversalRefId != null) {
            transactionReversalRepository.findByReferenceId(transactionReversalRefId)
                    .ifPresent(record::setTransactionReversal);
        }

        idempotencyRepository.save(record);
    }

    public void deleteClaim(IdempotencyRecord record) {
        idempotencyRepository.delete(record);
    }

    private void validateKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key header cannot be blank.");
        }
        if (idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw new InvalidIdempotencyKeyException(
                    "Idempotency-Key cannot exceed " + MAX_KEY_LENGTH + " characters.");
        }
    }

    private User getCurrentUser() {
        String username = securityService.getCurrentUsername();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedTransactionAccessException("Authenticated user not found."));
    }

    private String serialize(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize idempotent response.", ex);
        }
    }
}

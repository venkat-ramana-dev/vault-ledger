package dev.venkat.vault_ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.venkat.vault_ledger.bootstrap.VaultInitializer;
import dev.venkat.vault_ledger.dto.*;
import dev.venkat.vault_ledger.entity.Account;
import dev.venkat.vault_ledger.entity.AccountBalance;
import dev.venkat.vault_ledger.entity.IdempotencyRecord;
import dev.venkat.vault_ledger.entity.TransactionEntry;
import dev.venkat.vault_ledger.entity.TransactionHeader;
import dev.venkat.vault_ledger.enums.AccountStatus;
import dev.venkat.vault_ledger.enums.EntryDirection;
import dev.venkat.vault_ledger.enums.IdempotencyOperation;
import dev.venkat.vault_ledger.enums.TransactionType;
import dev.venkat.vault_ledger.exception.*;
import dev.venkat.vault_ledger.projection.AccountBalanceProjection;
import dev.venkat.vault_ledger.repository.AccountBalanceRepository;
import dev.venkat.vault_ledger.repository.AccountRepository;
import dev.venkat.vault_ledger.repository.TransactionEntryRepository;
import dev.venkat.vault_ledger.repository.TransactionHeaderRepository;
import dev.venkat.vault_ledger.specification.TransactionEntrySpecifications;
import dev.venkat.vault_ledger.util.TransactionDescriptionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

        private final AccountRepository accountRepository;

        private final AccountBalanceRepository accountBalanceRepository;

        private final TransactionHeaderRepository transactionHeaderRepository;

        private final TransactionEntryRepository transactionEntryRepository;

        private final AccountAuthorizationService accountAuthorizationService;

        private final TransactionLimitService transactionLimitService;

        private final IdempotencyService idempotencyService;

        private final ObjectMapper objectMapper;

        private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
                        "amount",
                        "createdAt");

        @Transactional
        public TransactionDto deposit(String accountNumber, AmountDto amountDto, String idempotencyKey) {
                IdempotencyRecord idempotencyRecord = idempotencyService.claimOrGetExisting(
                                idempotencyKey,
                                IdempotencyOperation.DEPOSIT,
                                accountNumber,
                                amountDto.amount());
                if (idempotencyRecord.getResponseStatus() != null) {
                        return deserialize(idempotencyRecord.getResponseBody(), TransactionDto.class);
                }

                log.info("Deposit initiated: Account Number: {}. Amount: {}",
                                accountNumber,
                                amountDto.amount());

                Account userAccount = accountAuthorizationService.getOwnedAccountForUpdate(accountNumber);

                Account vaultAccount = accountRepository
                                .findByAccountNumber(VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER)
                                .orElseThrow(() -> new AccountNotFoundException(
                                                "Account not found: " + VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER));

                if (userAccount.getAccountStatus() == AccountStatus.CLOSED) {
                        throw new AccountClosedException("Account is closed: " + accountNumber);
                }

                TransactionHeader savedTransactionHeader = createDoubleEntryTransaction(
                                TransactionType.DEPOSIT,
                                amountDto.amount(),
                                vaultAccount,
                                TransactionDescriptionUtil.systemVaultWithdrawal(userAccount),
                                userAccount,
                                TransactionDescriptionUtil.cashDeposit());

                log.info("Deposit completed. Account Number: {}. Amount: {}",
                                accountNumber,
                                amountDto.amount());
                TransactionDto response = TransactionDto.builder()
                                .transactionId(savedTransactionHeader.getReferenceId())
                                .transactionType(TransactionType.DEPOSIT)
                                .entryDirection(EntryDirection.CREDIT)
                                .amount(amountDto.amount())
                                .createdAt(savedTransactionHeader.getCreatedAt())
                                .build();

                idempotencyService.saveResponse(
                                idempotencyRecord,
                                HttpStatus.OK.value(),
                                response,
                                savedTransactionHeader.getReferenceId(),
                                null);

                return response;
        }

        @Transactional
        public TransactionDto withdraw(String accountNumber, AmountDto amountDto, String idempotencyKey) {
                IdempotencyRecord idempotencyRecord = idempotencyService.claimOrGetExisting(
                                idempotencyKey,
                                IdempotencyOperation.WITHDRAW,
                                accountNumber,
                                amountDto.amount());
                if (idempotencyRecord.getResponseStatus() != null) {
                        return deserialize(idempotencyRecord.getResponseBody(), TransactionDto.class);
                }

                log.info("Withdrawal initiated. Account Number: {}. Amount: {}",
                                accountNumber,
                                amountDto.amount());

                Account userAccount = accountAuthorizationService.getOwnedAccountForUpdate(accountNumber);

                Account vaultAccount = accountRepository
                                .findByAccountNumber(VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER)
                                .orElseThrow(() -> new AccountNotFoundException(
                                                "Account not found: " + VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER));

                if (userAccount.getAccountStatus() == AccountStatus.CLOSED) {
                        throw new AccountClosedException("Account is closed: " + accountNumber);
                }

                BigDecimal balance = getAccountBalance(userAccount.getId());

                if (balance.compareTo(amountDto.amount()) < 0) {
                        throw new InsufficientBalanceException(
                                        "Insufficient Balance. Cannot withdraw amount: " + amountDto.amount()
                                                        + " from balance: " + balance);
                }

                transactionLimitService.validateLimit(
                                userAccount.getId(),
                                TransactionType.WITHDRAWAL,
                                amountDto.amount());

                TransactionHeader savedTransactionHeader = createDoubleEntryTransaction(
                                TransactionType.WITHDRAWAL,
                                amountDto.amount(),
                                userAccount,
                                TransactionDescriptionUtil.cashWithdrawal(),
                                vaultAccount,
                                TransactionDescriptionUtil.systemVaultDeposit(userAccount));

                log.info("Withdrawal completed. Account Number: {}. Amount: {}",
                                accountNumber,
                                amountDto.amount());
                TransactionDto response = TransactionDto.builder()
                                .transactionId(savedTransactionHeader.getReferenceId())
                                .transactionType(TransactionType.WITHDRAWAL)
                                .entryDirection(EntryDirection.DEBIT)
                                .amount(amountDto.amount())
                                .createdAt(savedTransactionHeader.getCreatedAt())
                                .build();

                idempotencyService.saveResponse(
                                idempotencyRecord,
                                HttpStatus.OK.value(),
                                response,
                                savedTransactionHeader.getReferenceId(),
                                null);

                return response;
        }

        @Transactional
        public TransferTransactionDto transfer(
                        String fromAccountNumber,
                        TransferRequestDto transferRequestDto,
                        String idempotencyKey) {
                IdempotencyRecord idempotencyRecord = idempotencyService.claimOrGetExisting(
                                idempotencyKey,
                                IdempotencyOperation.TRANSFER,
                                fromAccountNumber,
                                transferRequestDto.toAccountNumber(),
                                transferRequestDto.amount());
                if (idempotencyRecord.getResponseStatus() != null) {
                        return deserialize(idempotencyRecord.getResponseBody(), TransferTransactionDto.class);
                }

                log.info("Transfer initiated. From Account Number: {}. To Account Number: {}. Amount: {}",
                                fromAccountNumber,
                                transferRequestDto.toAccountNumber(),
                                transferRequestDto.amount());
                String toAccountNumber = transferRequestDto.toAccountNumber();
                BigDecimal amount = transferRequestDto.amount();

                if (fromAccountNumber.equals(toAccountNumber)) {
                        throw new SameAccountTransferException(
                                        "Cannot transfer money to the same account: " + toAccountNumber);
                }

                LockedAccountPair accounts = lockAccountsInOrder(fromAccountNumber, toAccountNumber);
                Account fromAccount = accounts.fromAccount();
                Account toAccount = accounts.toAccount();

                validateActiveAndSufficientBalance(fromAccount, toAccount, amount);

                transactionLimitService.validateLimit(
                                fromAccount.getId(),
                                TransactionType.TRANSFER,
                                amount);

                TransactionHeader savedTransactionHeader = createDoubleEntryTransaction(
                                TransactionType.TRANSFER,
                                amount,
                                fromAccount,
                                TransactionDescriptionUtil.transferTo(toAccount),
                                toAccount,
                                TransactionDescriptionUtil.transferFrom(fromAccount));

                log.info("Transfer completed successfully. Header {}. Sender: {}.Receiver: {}.Amount: {}",
                                savedTransactionHeader.getId(),
                                fromAccount.getAccountHolderName(),
                                toAccount.getAccountHolderName(),
                                amount);

                TransferTransactionDto response = TransferTransactionDto.builder()
                                .transactionId(savedTransactionHeader.getReferenceId())
                                .fromAccountNumber(fromAccountNumber)
                                .fromAccountHolderName(fromAccount.getAccountHolderName())
                                .transactionType(TransactionType.TRANSFER)
                                .toAccountNumber(toAccountNumber)
                                .toAccountHolderName(toAccount.getAccountHolderName())
                                .amount(amount)
                                .createdAt(savedTransactionHeader.getCreatedAt())
                                .build();

                idempotencyService.saveResponse(
                                idempotencyRecord,
                                HttpStatus.OK.value(),
                                response,
                                savedTransactionHeader.getReferenceId(),
                                null);

                return response;
        }

        private <T> T deserialize(String json, Class<T> responseType) {
                try {
                        return objectMapper.readValue(json, responseType);
                } catch (JsonProcessingException ex) {
                        throw new IllegalStateException("Failed to deserialize cached idempotent response.", ex);
                }
        }

        @Transactional
        public TransactionHeader reverseTransfer(
                        String fromAccountNumber,
                        String toAccountNumber,
                        BigDecimal amount,
                        TransactionHeader originalTransactionHeader) {

                if (fromAccountNumber.equals(toAccountNumber)) {
                        throw new SameAccountTransferException(
                                        "Cannot reverse transfer on the same account: " + toAccountNumber);
                }

                LockedAccountPair accounts = lockAccountsInOrder(fromAccountNumber, toAccountNumber);
                Account fromAccount = accounts.fromAccount();
                Account toAccount = accounts.toAccount();

                validateActiveAndSufficientBalance(fromAccount, toAccount, amount);

                return createDoubleEntryTransaction(
                                TransactionType.REVERSAL,
                                amount,
                                fromAccount,
                                TransactionDescriptionUtil.reversalTo(toAccount),
                                toAccount,
                                TransactionDescriptionUtil.reversalFrom(fromAccount),
                                originalTransactionHeader);
        }

        private LockedAccountPair lockAccountsInOrder(String fromAccountNumber, String toAccountNumber) {
                Account fromAccount;
                Account toAccount;

                if (fromAccountNumber.compareTo(toAccountNumber) < 0) {
                        fromAccount = accountAuthorizationService.getOwnedAccountForUpdate(fromAccountNumber);
                        toAccount = accountRepository.findByAccountNumberForUpdate(toAccountNumber)
                                        .orElseThrow(() -> new AccountNotFoundException(
                                                        "Account not found: " + toAccountNumber));
                } else {
                        toAccount = accountRepository.findByAccountNumberForUpdate(toAccountNumber)
                                        .orElseThrow(() -> new AccountNotFoundException(
                                                        "Account not found: " + toAccountNumber));
                        fromAccount = accountAuthorizationService.getOwnedAccountForUpdate(fromAccountNumber);
                }

                return new LockedAccountPair(fromAccount, toAccount);
        }

        private void validateActiveAndSufficientBalance(Account fromAccount, Account toAccount, BigDecimal amount) {
                if (fromAccount.getAccountStatus() == AccountStatus.CLOSED) {
                        throw new AccountClosedException("Account is closed: " + fromAccount.getAccountNumber());
                }
                if (toAccount.getAccountStatus() == AccountStatus.CLOSED) {
                        throw new AccountClosedException("Account is closed: " + toAccount.getAccountNumber());
                }

                BigDecimal fromAccountBalance = getAccountBalance(fromAccount.getId());
                if (fromAccountBalance.compareTo(amount) < 0) {
                        throw new InsufficientBalanceException("Insufficient funds for transfer." +
                                        "Amount: " + amount +
                                        " Balance: " + fromAccountBalance);
                }
        }

        private record LockedAccountPair(Account fromAccount, Account toAccount) {
        }

        @Transactional(readOnly = true)
        public BigDecimal getAccountBalance(Long accountId) {
                return accountBalanceRepository.findById(accountId)
                                .map(AccountBalance::getBalance)
                                .orElseGet(() -> transactionEntryRepository.calculateBalanceByAccountId(accountId));
        }

        @Transactional(readOnly = true)
        public List<AccountBalanceProjection> getAccountBalances(List<Long> accountIds) {
                return transactionEntryRepository.calculateBalancesForAccounts(accountIds);
        }

        @Transactional
        public TransactionHeader createDoubleEntryTransaction(
                        TransactionType transactionType,
                        BigDecimal amount,
                        Account debitAccount,
                        String debitDescription,
                        Account creditAccount,
                        String creditDescription) {
                return createDoubleEntryTransaction(
                                transactionType,
                                amount,
                                debitAccount,
                                debitDescription,
                                creditAccount,
                                creditDescription,
                                null);
        }

        @Transactional
        public TransactionHeader createDoubleEntryTransaction(
                        TransactionType transactionType,
                        BigDecimal amount,
                        Account debitAccount,
                        String debitDescription,
                        Account creditAccount,
                        String creditDescription,
                        TransactionHeader originalTransactionHeader) {
                Instant createdAt = Instant.now();

                TransactionHeader transactionHeader = TransactionHeader.builder()
                                .referenceId(UUID.randomUUID())
                                .transactionType(transactionType)
                                .originalTransactionHeader(originalTransactionHeader)
                                .createdAt(createdAt)
                                .build();

                TransactionHeader savedHeader = transactionHeaderRepository.save(transactionHeader);

                TransactionEntry debitEntry = TransactionEntry.builder()
                                .amount(amount)
                                .entryDirection(EntryDirection.DEBIT)
                                .account(debitAccount)
                                .transactionHeader(savedHeader)
                                .description(debitDescription)
                                .createdAt(createdAt)
                                .build();

                TransactionEntry creditEntry = TransactionEntry.builder()
                                .amount(amount)
                                .entryDirection(EntryDirection.CREDIT)
                                .account(creditAccount)
                                .transactionHeader(savedHeader)
                                .description(creditDescription)
                                .createdAt(createdAt)
                                .build();

                transactionEntryRepository.save(debitEntry);
                transactionEntryRepository.save(creditEntry);

                if (!VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER.equals(debitAccount.getAccountNumber())) {
                        accountBalanceRepository.applyDebit(debitAccount.getId(), amount, createdAt);
                }
                if (!VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER.equals(creditAccount.getAccountNumber())) {
                        accountBalanceRepository.applyCredit(creditAccount.getId(), amount, createdAt);
                }

                return savedHeader;
        }

        @Transactional(readOnly = true)
        public Page<TransactionHistoryDto> getTransactionHistory(
                        String accountNumber,
                        Instant startDate,
                        Instant endDate,
                        BigDecimal minAmount,
                        BigDecimal maxAmount,
                        TransactionType transactionType,
                        int page,
                        int size,
                        String sortBy,
                        String sortDir) {
                Account userAccount = accountAuthorizationService.getOwnedAccount(accountNumber);

                if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
                        throw new IllegalArgumentException(
                                        "Invalid sort field. Allowed fields: " + ALLOWED_SORT_FIELDS);
                }

                Sort.Direction direction;

                try {
                        direction = Sort.Direction.fromString(sortDir);
                } catch (IllegalArgumentException ex) {
                        throw new IllegalArgumentException(
                                        "sortDir must be either ASC or DESC.");
                }

                Sort sort = Sort.by(direction, sortBy);

                if (page < 0) {
                        throw new InvalidPageRangeException(
                                        "Page cannot be negative");
                } else if (size <= 0 || size > 100) {
                        throw new InvalidSizeRangeException(
                                        "Size can be only from 1 to 100");
                }

                Pageable pageable = PageRequest.of(page, size, sort);

                if (minAmount != null && maxAmount != null
                                && minAmount.compareTo(maxAmount) > 0) {
                        throw new InvalidAmountRangeException(
                                        "Minimum amount cannot be greater than maximum amount.");
                }

                if (startDate != null && endDate != null
                                && startDate.isAfter(endDate)) {
                        throw new InvalidDateRangeException(
                                        "Start date cannot be after end date.");
                }

                Specification<TransactionEntry> spec = Specification.allOf(
                                TransactionEntrySpecifications.belongsToAccount(userAccount),
                                TransactionEntrySpecifications.dateBetween(startDate, endDate),
                                TransactionEntrySpecifications.amountBetween(minAmount, maxAmount),
                                TransactionEntrySpecifications.transactionType(transactionType));

                Page<TransactionEntry> entries = transactionEntryRepository.findAll(spec, pageable);

                return entries.map(entry -> TransactionHistoryDto.builder()
                                .transactionId(entry.getTransactionHeader().getReferenceId())
                                .transactionType(entry.getTransactionHeader().getTransactionType())
                                .entryDirection(entry.getEntryDirection())
                                .amount(entry.getAmount())
                                .description(entry.getDescription())
                                .createdAt(entry.getTransactionHeader().getCreatedAt())
                                .build());
        }

}
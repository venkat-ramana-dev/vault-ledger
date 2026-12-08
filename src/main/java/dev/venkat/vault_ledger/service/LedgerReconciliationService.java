package dev.venkat.vault_ledger.service;

import dev.venkat.vault_ledger.bootstrap.VaultInitializer;
import dev.venkat.vault_ledger.dto.AccountReconciliationDto;
import dev.venkat.vault_ledger.dto.HeaderMismatchDto;
import dev.venkat.vault_ledger.dto.TransactionIntegrityReportDto;
import dev.venkat.vault_ledger.entity.Account;
import dev.venkat.vault_ledger.entity.AccountBalance;
import dev.venkat.vault_ledger.exception.AccountNotFoundException;
import dev.venkat.vault_ledger.projection.AccountLedgerSummaryProjection;
import dev.venkat.vault_ledger.repository.AccountBalanceRepository;
import dev.venkat.vault_ledger.repository.AccountRepository;
import dev.venkat.vault_ledger.repository.TransactionEntryRepository;
import dev.venkat.vault_ledger.repository.TransactionHeaderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LedgerReconciliationService {

    private final TransactionHeaderRepository transactionHeaderRepository;
    private final TransactionEntryRepository transactionEntryRepository;
    private final AccountRepository accountRepository;
    private final AccountBalanceRepository accountBalanceRepository;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TransactionIntegrityReportDto reconcileTransactions() {
        List<HeaderMismatchDto> mismatches = transactionHeaderRepository.findMismatchedTransactionHeaders()
                .stream()
                .map(p -> HeaderMismatchDto.builder()
                        .transactionId(p.getTransactionId())
                        .transactionType(p.getTransactionType())
                        .debitSum(p.getDebitSum())
                        .creditSum(p.getCreditSum())
                        .entryCount(p.getEntryCount())
                        .createdAt(p.getCreatedAt())
                        .build())
                .toList();

        return TransactionIntegrityReportDto.builder()
                .checkedAt(Instant.now())
                .consistent(mismatches.isEmpty())
                .mismatchCount(mismatches.size())
                .mismatches(mismatches)
                .build();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AccountReconciliationDto reconcileAccount(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountNumber));

        AccountLedgerSummaryProjection ledgerSummary =
                transactionEntryRepository.summarizeCreditsAndDebitsByAccountId(account.getId());
        BigDecimal ledgerCredits = ledgerSummary.getTotalCredits();
        BigDecimal ledgerDebits = ledgerSummary.getTotalDebits();
        BigDecimal ledgerBalance = ledgerCredits.subtract(ledgerDebits);

        boolean systemAccount = VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER.equals(account.getAccountNumber());
        Instant checkedAt = Instant.now();

        if (systemAccount) {
            return AccountReconciliationDto.builder()
                    .checkedAt(checkedAt)
                    .accountNumber(account.getAccountNumber())
                    .systemAccount(true)
                    .storedCredits(null)
                    .storedDebits(null)
                    .storedBalance(null)
                    .ledgerCredits(ledgerCredits)
                    .ledgerDebits(ledgerDebits)
                    .ledgerBalance(ledgerBalance)
                    .matched(true)
                    .build();
        }

        AccountBalance stored = accountBalanceRepository.findById(account.getId()).orElse(null);
        BigDecimal storedCredits = stored != null ? stored.getTotalCredits() : null;
        BigDecimal storedDebits = stored != null ? stored.getTotalDebits() : null;
        BigDecimal storedBalance = stored != null ? stored.getBalance() : null;

        boolean matched = stored != null
                && storedCredits.compareTo(ledgerCredits) == 0
                && storedDebits.compareTo(ledgerDebits) == 0
                && storedBalance.compareTo(ledgerBalance) == 0;

        return AccountReconciliationDto.builder()
                .checkedAt(checkedAt)
                .accountNumber(account.getAccountNumber())
                .systemAccount(false)
                .storedCredits(storedCredits)
                .storedDebits(storedDebits)
                .storedBalance(storedBalance)
                .ledgerCredits(ledgerCredits)
                .ledgerDebits(ledgerDebits)
                .ledgerBalance(ledgerBalance)
                .matched(matched)
                .build();
    }
}

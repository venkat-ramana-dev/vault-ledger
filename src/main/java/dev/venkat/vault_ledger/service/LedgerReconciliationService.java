package dev.venkat.vault_ledger.service;

import dev.venkat.vault_ledger.dto.HeaderMismatchDto;
import dev.venkat.vault_ledger.dto.TransactionIntegrityReportDto;
import dev.venkat.vault_ledger.repository.TransactionHeaderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LedgerReconciliationService {

    private final TransactionHeaderRepository transactionHeaderRepository;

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
}

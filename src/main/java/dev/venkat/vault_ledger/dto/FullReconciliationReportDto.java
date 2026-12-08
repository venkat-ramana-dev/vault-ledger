package dev.venkat.vault_ledger.dto;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Builder
public record FullReconciliationReportDto(
        Instant checkedAt,
        boolean healthy,
        int transactionMismatchCount,
        List<HeaderMismatchDto> transactionMismatches,
        int accountMismatchCount,
        List<AccountBalanceMismatchDto> accountMismatches,
        BigDecimal totalUserBalances,
        BigDecimal vaultBalance,
        BigDecimal netSystemBalance,
        boolean conservationValid
) { }

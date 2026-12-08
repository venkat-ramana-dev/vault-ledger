package dev.venkat.vault_ledger.dto;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record AccountReconciliationDto(
        Instant checkedAt,
        String accountNumber,
        boolean systemAccount,
        BigDecimal storedCredits,
        BigDecimal storedDebits,
        BigDecimal storedBalance,
        BigDecimal ledgerCredits,
        BigDecimal ledgerDebits,
        BigDecimal ledgerBalance,
        boolean matched
) { }

package dev.venkat.vault_ledger.dto;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record AccountBalanceMismatchDto(
        String accountNumber,
        BigDecimal storedCredits,
        BigDecimal storedDebits,
        BigDecimal storedBalance,
        BigDecimal ledgerCredits,
        BigDecimal ledgerDebits,
        BigDecimal ledgerBalance
) { }

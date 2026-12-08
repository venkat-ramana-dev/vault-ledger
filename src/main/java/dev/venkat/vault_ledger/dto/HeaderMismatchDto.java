package dev.venkat.vault_ledger.dto;

import dev.venkat.vault_ledger.enums.TransactionType;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Builder
public record HeaderMismatchDto(
        UUID transactionId,
        TransactionType transactionType,
        BigDecimal debitSum,
        BigDecimal creditSum,
        long entryCount,
        Instant createdAt
) { }

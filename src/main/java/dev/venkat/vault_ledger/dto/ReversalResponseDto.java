package dev.venkat.vault_ledger.dto;

import dev.venkat.vault_ledger.enums.ReversalStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Builder
public record ReversalResponseDto(
        UUID reversalId,
        UUID originalTransactionId,
        UUID reversalTransactionId,
        String fromAccountHolderName,
        String toAccountHolderName,
        BigDecimal amount,
        ReversalStatus status,
        Instant requestedAt,
        Instant expiresAt,
        Instant respondedAt
) { }


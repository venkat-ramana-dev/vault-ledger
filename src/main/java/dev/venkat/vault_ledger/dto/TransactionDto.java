package dev.venkat.vault_ledger.dto;

import dev.venkat.vault_ledger.enums.EntryDirection;
import dev.venkat.vault_ledger.enums.TransactionType;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Builder
public record TransactionDto(UUID transactionId,
                             TransactionType transactionType,
                             EntryDirection entryDirection,
                             BigDecimal amount,
                             Instant createdAt) { }

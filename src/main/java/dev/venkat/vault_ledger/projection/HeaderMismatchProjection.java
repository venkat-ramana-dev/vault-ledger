package dev.venkat.vault_ledger.projection;

import dev.venkat.vault_ledger.enums.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface HeaderMismatchProjection {
    UUID getTransactionId();
    TransactionType getTransactionType();
    BigDecimal getDebitSum();
    BigDecimal getCreditSum();
    long getEntryCount();
    Instant getCreatedAt();
}

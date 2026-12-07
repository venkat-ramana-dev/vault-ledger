package dev.venkat.vault_ledger.enums;

public enum IdempotencyOperation {
    DEPOSIT,
    WITHDRAW,
    TRANSFER,
    REVERSAL_REQUEST,
    REVERSAL_APPROVAL
}

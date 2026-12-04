package dev.venkat.vault_ledger.exception;

public class ReversalConflictException extends RuntimeException {
    public ReversalConflictException(String message) {
        super(message);
    }
}


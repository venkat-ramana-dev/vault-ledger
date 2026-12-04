package dev.venkat.vault_ledger.exception;

public class ReversalExpiredException extends RuntimeException {
    public ReversalExpiredException(String message) {
        super(message);
    }
}


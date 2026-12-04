package dev.venkat.vault_ledger.exception;

public class ReversalNotFoundException extends RuntimeException {
    public ReversalNotFoundException(String message) {
        super(message);
    }
}

package dev.venkat.vault_ledger.util;

import dev.venkat.vault_ledger.enums.IdempotencyOperation;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class IdempotencyUtil {

    private IdempotencyUtil() {
    }

    public static String hashRequest(
            IdempotencyOperation operation,
            String targetIdentifier,
            Object... parts) {
        StringBuilder canonical = new StringBuilder();
        canonical.append(operation.name())
                .append('|')
                .append(targetIdentifier == null ? "" : targetIdentifier);

        for (Object part : parts) {
            canonical.append('|').append(normalize(part));
        }

        return sha256(canonical.toString());
    }

    private static String normalize(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return value.toString();
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }
}

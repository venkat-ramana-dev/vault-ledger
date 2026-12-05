package dev.venkat.vault_ledger.exception;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
public class DailyCountLimitExceededException extends RuntimeException {

    private final Instant nextAvailableAt;
    private final BigDecimal maxAmountAtNextAvailable;

    public DailyCountLimitExceededException(
            String message,
            Instant nextAvailableAt,
            BigDecimal maxAmountAtNextAvailable
    ) {
        super(message);
        this.nextAvailableAt = nextAvailableAt;
        this.maxAmountAtNextAvailable = maxAmountAtNextAvailable;
    }
}

package dev.venkat.vault_ledger.exception;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class DailyAmountLimitExceededException extends RuntimeException {

    private final BigDecimal remainingAmount;

    public DailyAmountLimitExceededException(String message, BigDecimal remainingAmount) {
        super(message);
        this.remainingAmount = remainingAmount;
    }
}

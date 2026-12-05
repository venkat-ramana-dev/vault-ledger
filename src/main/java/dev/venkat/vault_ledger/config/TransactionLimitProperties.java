package dev.venkat.vault_ledger.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "transaction.limits")
@Validated
@Getter
@Setter
public class TransactionLimitProperties {

    @Min(1)
    @Max(100)
    private int withdrawMaxCount = 3;

    @Min(1)
    @Max(100)
    private int transferMaxCount = 10;

    @NotNull
    @Positive
    @DecimalMax("100000000.00")
    private BigDecimal dailyMaxAmount = new BigDecimal("100000");

    @Min(1)
    @Max(168)
    private long windowHours = 24;
}

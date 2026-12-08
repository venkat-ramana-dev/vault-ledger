package dev.venkat.vault_ledger.projection;

import java.math.BigDecimal;

public interface AccountLedgerSummaryProjection {

    BigDecimal getTotalCredits();

    BigDecimal getTotalDebits();
}

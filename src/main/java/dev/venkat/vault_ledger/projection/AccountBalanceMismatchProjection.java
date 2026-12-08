package dev.venkat.vault_ledger.projection;

import java.math.BigDecimal;

public interface AccountBalanceMismatchProjection {

    String getAccountNumber();

    BigDecimal getStoredCredits();

    BigDecimal getStoredDebits();

    BigDecimal getStoredBalance();

    BigDecimal getLedgerCredits();

    BigDecimal getLedgerDebits();

    BigDecimal getLedgerBalance();
}

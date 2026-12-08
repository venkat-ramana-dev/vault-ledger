package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.AccountBalance;
import dev.venkat.vault_ledger.projection.AccountBalanceMismatchProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Repository
public interface AccountBalanceRepository extends JpaRepository<AccountBalance, Long> {

    List<AccountBalance> findByAccountIdIn(List<Long> accountIds);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE AccountBalance b
            SET b.totalCredits = b.totalCredits + :amount,
                b.balance = b.balance + :amount,
                b.updatedAt = :updatedAt
            WHERE b.accountId = :accountId
            """)
    int applyCredit(
            @Param("accountId") Long accountId,
            @Param("amount") BigDecimal amount,
            @Param("updatedAt") Instant updatedAt
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE AccountBalance b
            SET b.totalDebits = b.totalDebits + :amount,
                b.balance = b.balance - :amount,
                b.updatedAt = :updatedAt
            WHERE b.accountId = :accountId
            """)
    int applyDebit(
            @Param("accountId") Long accountId,
            @Param("amount") BigDecimal amount,
            @Param("updatedAt") Instant updatedAt
    );

    @Query("""
            SELECT a.accountNumber AS accountNumber,
                   b.totalCredits AS storedCredits,
                   b.totalDebits AS storedDebits,
                   b.balance AS storedBalance,
                   COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE 0 END), 0) AS ledgerCredits,
                   COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT THEN e.amount ELSE 0 END), 0) AS ledgerDebits,
                   COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE -e.amount END), 0) AS ledgerBalance
            FROM Account a
            LEFT JOIN AccountBalance b ON b.account = a
            LEFT JOIN TransactionEntry e ON e.account = a
            WHERE a.accountNumber <> :vaultAccountNumber
            GROUP BY a.id, a.accountNumber, b.accountId, b.totalCredits, b.totalDebits, b.balance
            HAVING b.accountId IS NULL
                OR b.totalCredits <> COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE 0 END), 0)
                OR b.totalDebits <> COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT THEN e.amount ELSE 0 END), 0)
                OR b.balance <> COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE -e.amount END), 0)
            """)
    List<AccountBalanceMismatchProjection> findMismatchedAccountBalances(
            @Param("vaultAccountNumber") String vaultAccountNumber
    );

    @Query("""
            SELECT COALESCE(SUM(b.balance), 0)
            FROM AccountBalance b
            WHERE b.account.accountNumber <> :vaultAccountNumber
            """)
    BigDecimal sumUserBalances(@Param("vaultAccountNumber") String vaultAccountNumber);
}

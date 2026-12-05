package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.AccountBalance;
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
}

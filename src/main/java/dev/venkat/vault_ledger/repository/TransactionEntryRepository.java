package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionEntry;
import dev.venkat.vault_ledger.enums.TransactionType;
import dev.venkat.vault_ledger.projection.AccountBalanceProjection;
import dev.venkat.vault_ledger.projection.AccountLedgerSummaryProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionEntryRepository extends
        JpaRepository<TransactionEntry, Long>,
        JpaSpecificationExecutor<TransactionEntry> {

    @Query("SELECT COALESCE(SUM(CASE WHEN t.entryDirection = 'CREDIT' THEN t.amount ELSE -t.amount END), 0) " +
            "FROM TransactionEntry t WHERE t.account.id = :accountId")
    BigDecimal calculateBalanceByAccountId(@Param("accountId") Long accountId);

    @EntityGraph(attributePaths = "transactionHeader")
    Page<TransactionEntry> findAll(
            Specification<TransactionEntry> spec,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"account", "account.user"})
    List<TransactionEntry> findByTransactionHeaderId(Long headerId);

    @Query("""
    SELECT t.account.id AS accountId,
           COALESCE(
               SUM(
                   CASE
                       WHEN t.entryDirection = 'CREDIT'
                       THEN t.amount
                       ELSE -t.amount
                   END
               ),
               0
           ) AS balance
    FROM TransactionEntry t
    WHERE t.account.id IN :accountIds
    GROUP BY t.account.id
    """)
    List<AccountBalanceProjection> calculateBalancesForAccounts(@Param("accountIds") List<Long> accountIds);

    @Query("""
            SELECT COUNT(t)
            FROM TransactionEntry t
            WHERE t.account.id = :accountId
              AND t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT
              AND t.transactionHeader.transactionType = :transactionType
              AND t.createdAt >= :cutoff
            """)
    long countDebitEntriesSince(
            @Param("accountId") Long accountId,
            @Param("transactionType") TransactionType transactionType,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT MIN(t.createdAt)
            FROM TransactionEntry t
            WHERE t.account.id = :accountId
              AND t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT
              AND t.transactionHeader.transactionType = :transactionType
              AND t.createdAt >= :cutoff
            """)
    Optional<Instant> findOldestDebitEntryTimeSince(
            @Param("accountId") Long accountId,
            @Param("transactionType") TransactionType transactionType,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM TransactionEntry t
            WHERE t.account.id = :accountId
              AND t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT
              AND t.transactionHeader.transactionType IN :transactionTypes
              AND t.createdAt >= :cutoff
            """)
    BigDecimal sumDebitAmountSince(
            @Param("accountId") Long accountId,
            @Param("transactionTypes") List<TransactionType> transactionTypes,
            @Param("cutoff") Instant cutoff
    );

    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM TransactionEntry t
            WHERE t.account.id = :accountId
              AND t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT
              AND t.transactionHeader.transactionType IN :transactionTypes
              AND t.createdAt > :after
            """)
    BigDecimal sumDebitAmountAfter(
            @Param("accountId") Long accountId,
            @Param("transactionTypes") List<TransactionType> transactionTypes,
            @Param("after") Instant after
    );

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN t.amount ELSE 0 END), 0) AS totalCredits,
                   COALESCE(SUM(CASE WHEN t.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT THEN t.amount ELSE 0 END), 0) AS totalDebits
            FROM TransactionEntry t
            WHERE t.account.id = :accountId
            """)
    AccountLedgerSummaryProjection summarizeCreditsAndDebitsByAccountId(@Param("accountId") Long accountId);
}

package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionHeader;
import dev.venkat.vault_ledger.projection.HeaderMismatchProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionHeaderRepository extends JpaRepository<TransactionHeader, Long> {

    Optional<TransactionHeader> findByReferenceId(UUID referenceId);

    @Query("""
            SELECT h.referenceId AS transactionId,
                   h.transactionType AS transactionType,
                   COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT THEN e.amount ELSE 0 END), 0) AS debitSum,
                   COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE 0 END), 0) AS creditSum,
                   COUNT(e.id) AS entryCount,
                   h.createdAt AS createdAt
            FROM TransactionHeader h
            LEFT JOIN TransactionEntry e ON e.transactionHeader = h
            GROUP BY h.id, h.referenceId, h.transactionType, h.createdAt
            HAVING COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.DEBIT THEN e.amount ELSE 0 END), 0)
                   <> COALESCE(SUM(CASE WHEN e.entryDirection = dev.venkat.vault_ledger.enums.EntryDirection.CREDIT THEN e.amount ELSE 0 END), 0)
                OR COUNT(e.id) <> 2
            """)
    List<HeaderMismatchProjection> findMismatchedTransactionHeaders();
}

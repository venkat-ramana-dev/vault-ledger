package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionReversal;
import dev.venkat.vault_ledger.enums.ReversalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TransactionReversalRepository extends JpaRepository<TransactionReversal, Long> {

    Optional<TransactionReversal> findByReferenceId(UUID referenceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM TransactionReversal r WHERE r.referenceId = :referenceId")
    Optional<TransactionReversal> findByReferenceIdForUpdate(@Param("referenceId") UUID referenceId);

    Optional<TransactionReversal> findTopByOriginalTransactionIdOrderByRequestedAtDesc(Long originalTransactionId);

    @Query("""
            SELECT r
            FROM TransactionReversal r
            JOIN TransactionEntry e ON e.transactionHeader = r.originalTransaction
            WHERE e.entryDirection = 'CREDIT'
              AND e.account.user.username = :username
              AND r.status = :status
              AND r.expiresAt > :now
            ORDER BY r.requestedAt DESC
            """)
    List<TransactionReversal> findPendingForRecipient(
            @Param("username") String username,
            @Param("status") ReversalStatus status,
            @Param("now") Instant now
    );

    @Modifying
    @Query("""
            UPDATE TransactionReversal r
            SET r.status = :expiredStatus
            WHERE r.status = :pendingStatus
              AND r.expiresAt <= :now
            """)
    int expirePendingReversals(
            @Param("pendingStatus") ReversalStatus pendingStatus,
            @Param("expiredStatus") ReversalStatus expiredStatus,
            @Param("now") Instant now
    );
}

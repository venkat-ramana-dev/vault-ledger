package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    @Query(value = """
            INSERT INTO idempotency_records
                (user_id, idempotency_key, operation, request_hash, created_at, expires_at)
            VALUES
                (:userId, :idempotencyKey, :operation, :requestHash, :createdAt, :expiresAt)
            ON CONFLICT (user_id, idempotency_key) DO NOTHING
            RETURNING *
            """, nativeQuery = true)
    Optional<IdempotencyRecord> claimKey(
            @Param("userId") Long userId,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("operation") String operation,
            @Param("requestHash") String requestHash,
            @Param("createdAt") Instant createdAt,
            @Param("expiresAt") Instant expiresAt
    );

    Optional<IdempotencyRecord> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    @Modifying
    @Query("DELETE FROM IdempotencyRecord r WHERE r.expiresAt <= :now")
    int deleteExpiredRecords(@Param("now") Instant now);
}

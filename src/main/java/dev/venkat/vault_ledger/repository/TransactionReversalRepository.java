package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionReversal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TransactionReversalRepository extends JpaRepository<TransactionReversal, Long> {

    Optional<TransactionReversal> findByReferenceId(UUID referenceId);

    Optional<TransactionReversal> findTopByOriginalTransactionIdOrderByRequestedAtDesc(Long originalTransactionId);
}

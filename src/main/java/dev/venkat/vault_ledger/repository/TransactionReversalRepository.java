package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionReversal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TransactionReversalRepository extends JpaRepository<TransactionReversal, Long> {

    Optional<TransactionReversal> findTopByOriginalTransactionIdOrderByRequestedAtDesc(Long originalTransactionId);
}

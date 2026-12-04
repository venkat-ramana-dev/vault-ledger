package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.TransactionHeader;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TransactionHeaderRepository extends JpaRepository<TransactionHeader, Long> {

    Optional<TransactionHeader> findByReferenceId(UUID referenceId);
}

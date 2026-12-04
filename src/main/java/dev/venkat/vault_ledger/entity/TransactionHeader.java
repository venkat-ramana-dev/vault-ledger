package dev.venkat.vault_ledger.entity;

import dev.venkat.vault_ledger.enums.TransactionType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transaction_headers")

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransactionHeader {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "header_id", updatable = false)
    private Long id;

    @Column(name = "reference_id", nullable = false, updatable = false, unique = true)
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, updatable = false)
    private TransactionType transactionType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "original_transaction_header_id", updatable = false, unique = true)
    private TransactionHeader originalTransactionHeader;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

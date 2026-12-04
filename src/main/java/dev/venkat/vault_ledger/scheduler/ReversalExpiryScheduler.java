package dev.venkat.vault_ledger.scheduler;

import dev.venkat.vault_ledger.enums.ReversalStatus;
import dev.venkat.vault_ledger.repository.TransactionReversalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReversalExpiryScheduler {

    private final TransactionReversalRepository transactionReversalRepository;

    @Scheduled(fixedRateString = "${reversal.expiry-check-interval-ms:3600000}")
    @Transactional
    public void expireOverdueReversals() {
        int expiredCount = transactionReversalRepository.expirePendingReversals(
                ReversalStatus.PENDING,
                ReversalStatus.EXPIRED,
                Instant.now());
        if (expiredCount > 0) {
            log.info("Expired {} overdue reversal request(s).", expiredCount);
        }
    }
}

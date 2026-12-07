package dev.venkat.vault_ledger.scheduler;

import dev.venkat.vault_ledger.repository.IdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
public class IdempotencyCleanupScheduler {

    private final IdempotencyRepository idempotencyRepository;

    /**
     * Periodically removes expired idempotency records without touching ledger tables.
     */
    @Scheduled(fixedRateString = "${idempotency.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpiredRecords() {
        int deletedCount = idempotencyRepository.deleteExpiredRecords(Instant.now());
        if (deletedCount > 0) {
            log.info("Deleted {} expired idempotency record(s).", deletedCount);
        }
    }
}

package dev.venkat.vault_ledger.service;

import dev.venkat.vault_ledger.config.TransactionLimitProperties;
import dev.venkat.vault_ledger.enums.TransactionType;
import dev.venkat.vault_ledger.exception.DailyAmountLimitExceededException;
import dev.venkat.vault_ledger.exception.DailyCountLimitExceededException;
import dev.venkat.vault_ledger.repository.TransactionEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransactionLimitService {

    private static final List<TransactionType> LIMITED_TYPES = List.of(
            TransactionType.WITHDRAWAL,
            TransactionType.TRANSFER
    );

    private final TransactionEntryRepository transactionEntryRepository;
    private final TransactionLimitProperties limitProperties;

    /**
     * Enforces rolling-window transaction count and combined outgoing amount limits
     * for WITHDRAWAL and TRANSFER operations. Must be called inside a transaction
     * after acquiring the account lock.
     */
    public void validateLimit(Long accountId, TransactionType type, BigDecimal requestedAmount) {
        if (!LIMITED_TYPES.contains(type)) {
            return;
        }

        Duration window = Duration.ofHours(limitProperties.getWindowHours());
        Instant now = Instant.now();
        Instant cutoff = now.minus(window);

        int maxCount = type == TransactionType.WITHDRAWAL
                ? limitProperties.getWithdrawMaxCount()
                : limitProperties.getTransferMaxCount();

        long recentCount = transactionEntryRepository.countDebitEntriesSince(accountId, type, cutoff);
        if (recentCount >= maxCount) {
            Instant oldestCreatedAt = transactionEntryRepository
                    .findOldestDebitEntryTimeSince(accountId, type, cutoff)
                    .orElse(now);
            Instant nextAvailableAt = oldestCreatedAt.plus(window);

            BigDecimal usedAfterOldest = transactionEntryRepository.sumDebitAmountAfter(
                    accountId, LIMITED_TYPES, oldestCreatedAt);
            BigDecimal maxAmountAtNextAvailable = limitProperties.getDailyMaxAmount()
                    .subtract(usedAfterOldest)
                    .max(BigDecimal.ZERO);

            String message = String.format(
                    "%s limit of %d transactions in %d hours exceeded. Next available at %s with max amount %s.",
                    type, maxCount, limitProperties.getWindowHours(), nextAvailableAt, maxAmountAtNextAvailable
            );
            throw new DailyCountLimitExceededException(message, nextAvailableAt, maxAmountAtNextAvailable);
        }

        BigDecimal usedAmount = transactionEntryRepository.sumDebitAmountSince(accountId, LIMITED_TYPES, cutoff);
        BigDecimal dailyMaxAmount = limitProperties.getDailyMaxAmount();

        if (usedAmount.add(requestedAmount).compareTo(dailyMaxAmount) > 0) {
            BigDecimal remainingAmount = dailyMaxAmount.subtract(usedAmount).max(BigDecimal.ZERO);
            String message = String.format(
                    "Transaction amount limit of %s in %d hours exceeded. Remaining limit available: %s.",
                    dailyMaxAmount, limitProperties.getWindowHours(), remainingAmount
            );
            throw new DailyAmountLimitExceededException(message, remainingAmount);
        }
    }
}

package dev.venkat.vault_ledger.dto;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record TransactionIntegrityReportDto(
        Instant checkedAt,
        boolean consistent,
        int mismatchCount,
        List<HeaderMismatchDto> mismatches
) { }

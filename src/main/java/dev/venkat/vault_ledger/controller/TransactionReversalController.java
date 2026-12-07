package dev.venkat.vault_ledger.controller;

import dev.venkat.vault_ledger.dto.ReversalResponseDto;
import dev.venkat.vault_ledger.service.TransactionReversalService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class TransactionReversalController {

    private final TransactionReversalService transactionReversalService;

    @PostMapping("/transactions/{transactionId}/reversal-requests")
    public ResponseEntity<ReversalResponseDto> initiateReversal(
            @PathVariable UUID transactionId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        ReversalResponseDto response = transactionReversalService.initiateReversal(transactionId, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/reversal-requests/{reversalId}/approve")

    public ResponseEntity<ReversalResponseDto> approveReversal(
            @PathVariable UUID reversalId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        ReversalResponseDto response = transactionReversalService.approveReversal(reversalId, idempotencyKey);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/reversal-requests/{reversalId}")
    public ResponseEntity<ReversalResponseDto> getReversal(@PathVariable UUID reversalId) {
        ReversalResponseDto response = transactionReversalService.getReversal(reversalId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/reversal-requests/pending")
    public ResponseEntity<List<ReversalResponseDto>> getPendingReversals() {
        List<ReversalResponseDto> pending = transactionReversalService.getPendingReversalsForRecipient();
        return ResponseEntity.ok(pending);
    }
}

package dev.venkat.vault_ledger.controller;

import dev.venkat.vault_ledger.dto.AccountReconciliationDto;
import dev.venkat.vault_ledger.dto.FullReconciliationReportDto;
import dev.venkat.vault_ledger.dto.TransactionIntegrityReportDto;
import dev.venkat.vault_ledger.service.LedgerReconciliationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/reconciliation")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class ReconciliationController {

    private final LedgerReconciliationService ledgerReconciliationService;

    @GetMapping("/transactions")
    public ResponseEntity<TransactionIntegrityReportDto> reconcileTransactions() {
        return ResponseEntity.ok(ledgerReconciliationService.reconcileTransactions());
    }

    @GetMapping("/accounts/{accountNumber}")
    public ResponseEntity<AccountReconciliationDto> reconcileAccount(@PathVariable String accountNumber) {
        return ResponseEntity.ok(ledgerReconciliationService.reconcileAccount(accountNumber));
    }

    @GetMapping("/report")
    public ResponseEntity<FullReconciliationReportDto> generateFullReport() {
        return ResponseEntity.ok(ledgerReconciliationService.generateFullReport());
    }
}

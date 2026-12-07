package dev.venkat.vault_ledger.controller;

import dev.venkat.vault_ledger.dto.*;
import dev.venkat.vault_ledger.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
@Validated
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("/{accountNumber}/deposit")
    public ResponseEntity<TransactionDto> deposit(@PathVariable String accountNumber,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AmountDto amount) {

        TransactionDto transactionDto = transactionService.deposit(accountNumber, amount, idempotencyKey);
        return ResponseEntity.ok(transactionDto);
    }

    @PostMapping("/{accountNumber}/withdraw")
    public ResponseEntity<TransactionDto> withdraw(@PathVariable String accountNumber,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AmountDto amount) {
        TransactionDto transactionDto = transactionService.withdraw(accountNumber, amount, idempotencyKey);
        return ResponseEntity.ok(transactionDto);
    }

    @PostMapping("/{fromAccountNumber}/transfer")
    public ResponseEntity<TransferTransactionDto> transfer(@PathVariable String fromAccountNumber,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequestDto transferRequestDto) {
        TransferTransactionDto transferTransactionDto = transactionService.transfer(fromAccountNumber,
                transferRequestDto, idempotencyKey);
        return ResponseEntity.ok(transferTransactionDto);
    }

}

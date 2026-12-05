package dev.venkat.vault_ledger.service;

import dev.venkat.vault_ledger.bootstrap.VaultInitializer;
import dev.venkat.vault_ledger.dto.AccountDto;
import dev.venkat.vault_ledger.dto.CreateAccountRequestDto;
import dev.venkat.vault_ledger.entity.Account;
import dev.venkat.vault_ledger.entity.AccountBalance;
import dev.venkat.vault_ledger.entity.User;
import dev.venkat.vault_ledger.enums.AccountStatus;
import dev.venkat.vault_ledger.enums.TransactionType;
import dev.venkat.vault_ledger.exception.*;
import dev.venkat.vault_ledger.mapper.AccountMapper;
import dev.venkat.vault_ledger.projection.AccountBalanceProjection;
import dev.venkat.vault_ledger.repository.AccountBalanceRepository;
import dev.venkat.vault_ledger.repository.AccountRepository;
import dev.venkat.vault_ledger.specification.AccountSpecifications;
import dev.venkat.vault_ledger.util.TransactionDescriptionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {

    private final AccountRepository accountRepository;

    private final AccountBalanceRepository accountBalanceRepository;

    private final TransactionService transactionService;

    private final SecurityService securityService;

    private final AccountAuthorizationService accountAuthorizationService;

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("createdAt", "accountNumber", "accountHolderName", "accountStatus");

    @Transactional
    public AccountDto createAccount(User user, CreateAccountRequestDto createAccountRequestDto) {

        log.info("Creating new account for {}",
                createAccountRequestDto.accountHolderName());

        String accountHolderName = createAccountRequestDto.accountHolderName();
        String accountNumber = generateAccountNumber();
        Account account = Account.builder()
                .accountNumber(accountNumber)
                .accountHolderName(accountHolderName)
                .accountStatus(AccountStatus.ACTIVE)
                .user(user)
                .createdAt(user.getCreatedAt())
                .build();

        Account savedAccount = accountRepository.save(account);
        log.info("New account is created successfully. Account Number: {}. Account Holder Name: {}",
                accountNumber,
                accountHolderName);

        AccountBalance accountBalance = AccountBalance.builder()
                .account(savedAccount)
                .totalCredits(BigDecimal.ZERO)
                .totalDebits(BigDecimal.ZERO)
                .balance(BigDecimal.ZERO)
                .updatedAt(savedAccount.getCreatedAt())
                .build();
        accountBalanceRepository.save(accountBalance);

        if (createAccountRequestDto.initialDeposit().compareTo(BigDecimal.ZERO) > 0) {
            log.info("Processing initial deposit of {} for account {}",
                    createAccountRequestDto.initialDeposit(),
                    savedAccount);
            Account vault = accountRepository.findByAccountNumber(VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER)
                    .orElseThrow(() -> new AccountNotFoundException("System error: Vault account not found. AccountNumber: " +
                            VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER));

            transactionService.createDoubleEntryTransaction(
                    TransactionType.INITIAL_DEPOSIT,
                    createAccountRequestDto.initialDeposit(),
                    vault,
                    TransactionDescriptionUtil.systemVaultWithdrawal(savedAccount),
                    savedAccount,
                    TransactionDescriptionUtil.initialDeposit()
            );
        }
        BigDecimal startingBalance = createAccountRequestDto.initialDeposit();
        log.info("Initial deposit is processed.");
        return AccountMapper.mapToAccountDto(savedAccount, startingBalance);
    }

    @Transactional(readOnly = true)
    public AccountDto getAccountDetails(String accountNumber) {
        Account account = accountAuthorizationService.getOwnedAccount(accountNumber);
        BigDecimal currentBalance = transactionService.getAccountBalance(account.getId());
        return AccountMapper.mapToAccountDto(account, currentBalance);
    }

    @Transactional(readOnly = true)
    public AccountDto getAccountDetails(User user) {
        Account account = accountRepository.findByUser(user)
                .orElseThrow(() -> new AccountNotFoundException("Account not found for username: " + user.getUsername()));
        BigDecimal currentBalance = transactionService.getAccountBalance(account.getId());
        return AccountMapper.mapToAccountDto(account, currentBalance);
    }

    @Transactional(readOnly = true)
    public Page<AccountDto> getAllAccounts(
            String accountStatus,
            Instant startDate,
            Instant endDate,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {

        AccountStatus status = null;

        if (accountStatus != null && !accountStatus.isBlank()) {
            try {
                status = AccountStatus.valueOf(accountStatus.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(
                        "Invalid account status: " + accountStatus
                );
            }
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException(
                    "Invalid sort field. Allowed fields: " + ALLOWED_SORT_FIELDS
            );
        }

        Sort.Direction direction;

        try {
            direction = Sort.Direction.fromString(sortDir);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "sortDir must be either ASC or DESC."
            );
        }

        if (page < 0) {
            throw new InvalidPageRangeException("Page cannot be negative.");
        }

        if (size <= 0 || size > 100) {
            throw new InvalidSizeRangeException("Size can be only from 1 to 100.");
        }

        if (startDate != null && endDate != null
                && startDate.isAfter(endDate)) {
            throw new InvalidDateRangeException(
                    "Start date cannot be after end date."
            );
        }

        Pageable pageable = PageRequest.of(
                page, size, Sort.by(direction, sortBy)
        );

        Specification<Account> spec = Specification.allOf(
                AccountSpecifications.accountStatus(status),
                AccountSpecifications.dateBetween(startDate, endDate)
        );

        Page<Account> accounts = accountRepository.findAll(spec, pageable);

        if (accounts.isEmpty()) {
            return Page.empty(pageable);
        }

        List<Long> accountIds = accounts.getContent()
                .stream()
                .map(Account::getId)
                .toList();

        List<AccountBalance> balances =
                accountBalanceRepository.findByAccountIdIn(accountIds);

        Map<Long, BigDecimal> balanceMap = new HashMap<>();

        for (AccountBalance balance : balances) {
            balanceMap.put(balance.getAccountId(), balance.getBalance());
        }

        return accounts.map(account -> {
            BigDecimal balance = balanceMap.get(account.getId());
            if (balance == null) {
                balance = VaultInitializer.SYSTEM_VAULT_ACCOUNT_NUMBER.equals(account.getAccountNumber())
                        ? transactionService.getAccountBalance(account.getId())
                        : BigDecimal.ZERO;
            }
            return AccountMapper.mapToAccountDto(account, balance);
        });
    }

    @Transactional
    public String closeAccount(String accountNumber) {
        log.info("Closing account. {}",accountNumber);
        String username = securityService.getCurrentUsername();

        Account account = accountRepository.findOwnedAccountForUpdate(accountNumber, username)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountNumber));

        if (account.getAccountStatus() == AccountStatus.CLOSED) {
            throw new AccountClosedException("Account is already closed: " + accountNumber);
        }

        BigDecimal balance = transactionService.getAccountBalance(account.getId());

        if (balance.compareTo(BigDecimal.ZERO) != 0) {
            throw new AccountClosureException("Account cannot be closed because its balance is not zero. Current balance: " + balance);
        }

        account.setAccountStatus(AccountStatus.CLOSED);
        accountRepository.save(account);
        log.info("Account closed successfully. {}",accountNumber);
        return "Account closed successfully with Acc No : " + account.getAccountNumber();
    }


    private String generateAccountNumber() {

        long maxId = accountRepository.findMaxAccountId();

        long nextNumber = maxId + 1L + 1_000_000_000L;

        return "ACC" + nextNumber;
    }
}

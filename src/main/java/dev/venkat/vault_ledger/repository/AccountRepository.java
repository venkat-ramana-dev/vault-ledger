package dev.venkat.vault_ledger.repository;

import dev.venkat.vault_ledger.entity.Account;
import dev.venkat.vault_ledger.entity.TransactionEntry;
import dev.venkat.vault_ledger.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends
        JpaRepository<Account, Long>,
        JpaSpecificationExecutor<Account> {

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);

    //"SELECT ... FOR UPDATE"
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber = :accountNumber")
    Optional<Account> findByAccountNumberForUpdate(String accountNumber);

    Optional<Account> findByAccountNumberAndUser_Username(
            String accountNumber,
            String username
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a
        FROM Account a
        WHERE a.accountNumber = :accountNumber
        AND a.user.username = :username
        """)
    Optional<Account> findOwnedAccountForUpdate(
            @Param("accountNumber") String accountNumber,
            @Param("username") String username
    );

    Optional<Account> findByUser(User user);

    @Query("""
    SELECT COALESCE(MAX(a.id), 0L)
    FROM Account a
    """)
    long findMaxAccountId();

    @EntityGraph(attributePaths = "user")
    Page<Account> findAll(
            Specification<Account> spec,
            Pageable pageable
    );
}

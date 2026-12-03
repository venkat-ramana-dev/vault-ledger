package dev.venkat.vault_ledger.specification;

import dev.venkat.vault_ledger.entity.Account;
import dev.venkat.vault_ledger.enums.AccountStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

public class AccountSpecifications {

    public static Specification<Account> accountStatus(AccountStatus accountStatus) {
        return (root, query, cb) -> {
            if (accountStatus == null) return cb.conjunction();

            return cb.equal(root.get("accountStatus"), accountStatus);
        };
    }

    public static Specification<Account> dateBetween(Instant startDate, Instant endDate) {
        return (root, query, cb) -> {
            if (startDate == null && endDate == null) return cb.conjunction();

            if (startDate != null && endDate != null) {
                return cb.between(root.get("createdAt"), startDate, endDate);
            } else if (startDate != null) {
                return cb.greaterThanOrEqualTo(root.get("createdAt"), startDate);
            } else {
                return cb.lessThanOrEqualTo(root.get("createdAt"), endDate);
            }
        };
    }
}
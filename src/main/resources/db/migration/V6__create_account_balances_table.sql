CREATE TABLE account_balances
(
    account_id    BIGINT PRIMARY KEY,
    total_credits NUMERIC(19, 4)           NOT NULL DEFAULT 0,
    total_debits  NUMERIC(19, 4)           NOT NULL DEFAULT 0,
    balance       NUMERIC(19, 4)           NOT NULL DEFAULT 0,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_account_balances_account
        FOREIGN KEY (account_id)
        REFERENCES accounts (account_id)
);

INSERT INTO account_balances (account_id, total_credits, total_debits, balance, updated_at)
SELECT
    a.account_id,
    COALESCE(SUM(CASE WHEN t.entry_direction = 'CREDIT' THEN t.amount ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN t.entry_direction = 'DEBIT' THEN t.amount ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN t.entry_direction = 'CREDIT' THEN t.amount ELSE -t.amount END), 0),
    NOW()
FROM accounts a
LEFT JOIN transaction_entries t ON t.account_id = a.account_id
WHERE a.account_number <> 'SYS-VAULT-0000'
GROUP BY a.account_id;

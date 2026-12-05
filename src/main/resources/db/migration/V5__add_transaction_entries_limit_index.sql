CREATE INDEX idx_transaction_entries_account_direction_created
    ON transaction_entries (account_id, entry_direction, created_at);

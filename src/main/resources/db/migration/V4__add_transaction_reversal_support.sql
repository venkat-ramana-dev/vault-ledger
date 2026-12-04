ALTER TABLE transaction_headers
    ADD COLUMN reference_id UUID;

UPDATE transaction_headers
SET reference_id = gen_random_uuid()
WHERE reference_id IS NULL;

ALTER TABLE transaction_headers
    ALTER COLUMN reference_id SET NOT NULL;

ALTER TABLE transaction_headers
    ADD CONSTRAINT uq_transaction_headers_reference_id UNIQUE (reference_id);

ALTER TABLE transaction_headers
    ADD COLUMN original_transaction_id BIGINT NULL;

ALTER TABLE transaction_headers
    ADD CONSTRAINT fk_transaction_headers_original
        FOREIGN KEY (original_transaction_id)
        REFERENCES transaction_headers (header_id);

ALTER TABLE transaction_headers
    ADD CONSTRAINT uq_transaction_headers_original_tx UNIQUE (original_transaction_id);

CREATE INDEX idx_transaction_entries_header_id
    ON transaction_entries (header_id);

CREATE TABLE transaction_reversals
(
    id                      BIGSERIAL PRIMARY KEY,
    reference_id            UUID                        NOT NULL UNIQUE,
    original_transaction_id BIGINT                      NOT NULL,
    requested_by            BIGINT                      NOT NULL,
    responded_by            BIGINT                      NULL,
    status                  VARCHAR(50)                 NOT NULL,
    requested_at            TIMESTAMP WITH TIME ZONE    NOT NULL,
    expires_at              TIMESTAMP WITH TIME ZONE    NOT NULL,
    responded_at            TIMESTAMP WITH TIME ZONE    NULL,
    reversal_transaction_id BIGINT                      NULL UNIQUE,

    CONSTRAINT fk_reversal_original_transaction
        FOREIGN KEY (original_transaction_id)
        REFERENCES transaction_headers (header_id),

    CONSTRAINT fk_reversal_requested_by
        FOREIGN KEY (requested_by)
        REFERENCES users (user_id),

    CONSTRAINT fk_reversal_responded_by
        FOREIGN KEY (responded_by)
        REFERENCES users (user_id),

    CONSTRAINT fk_reversal_transaction
        FOREIGN KEY (reversal_transaction_id)
        REFERENCES transaction_headers (header_id)
);

CREATE UNIQUE INDEX uq_active_reversal_per_transaction
    ON transaction_reversals (original_transaction_id)
    WHERE status IN ('PENDING', 'APPROVED');

CREATE INDEX idx_transaction_reversals_status_expires_at
    ON transaction_reversals (status, expires_at);


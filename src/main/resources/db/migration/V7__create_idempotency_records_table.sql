CREATE TABLE idempotency_records
(
    id                      BIGSERIAL PRIMARY KEY,
    user_id                 BIGINT                   NOT NULL,
    idempotency_key         VARCHAR(180)             NOT NULL,
    operation               VARCHAR(50)              NOT NULL,
    request_hash            VARCHAR(64)              NOT NULL,
    transaction_header_id   BIGINT                   NULL,
    transaction_reversal_id BIGINT                   NULL,
    response_status         INTEGER                  NULL,
    response_body           JSONB                    NULL,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at              TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_idempotency_user
        FOREIGN KEY (user_id)
        REFERENCES users (user_id),

    CONSTRAINT fk_idempotency_transaction_header
        FOREIGN KEY (transaction_header_id)
        REFERENCES transaction_headers (header_id),

    CONSTRAINT fk_idempotency_transaction_reversal
        FOREIGN KEY (transaction_reversal_id)
        REFERENCES transaction_reversals (id),

    CONSTRAINT uq_idempotency_user_key
        UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_idempotency_records_expires_at
    ON idempotency_records (expires_at);

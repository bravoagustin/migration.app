CREATE TABLE batch_runs (
    id                  UUID PRIMARY KEY,
    job_execution_id    BIGINT,
    filename            VARCHAR(255) NOT NULL,
    file_hash_sha256    VARCHAR(64) NOT NULL,
    storage_path        VARCHAR(512) NOT NULL,
    period_from         DATE NOT NULL,
    period_to           DATE NOT NULL,
    status              VARCHAR(32) NOT NULL,
    total_records       INTEGER NOT NULL DEFAULT 0,
    valid_records       INTEGER NOT NULL DEFAULT 0,
    quarantine_records  INTEGER NOT NULL DEFAULT 0,
    matched_records     INTEGER NOT NULL DEFAULT 0,
    discrepancy_records INTEGER NOT NULL DEFAULT 0,
    error_message       TEXT,
    started_at          TIMESTAMPTZ,
    finished_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_batch_runs_active_file_hash
    ON batch_runs (file_hash_sha256)
    WHERE status IN ('QUEUED', 'RUNNING', 'COMPLETED', 'COMPLETED_WITH_ERRORS');

CREATE INDEX idx_batch_runs_status_period
    ON batch_runs (status, period_from, period_to);

CREATE TABLE internal_invoices (
    id                  BIGSERIAL PRIMARY KEY,
    cuit_emisor         VARCHAR(11) NOT NULL,
    razon_social_emisor VARCHAR(255) NOT NULL,
    tipo_comprobante    VARCHAR(10) NOT NULL,
    punto_venta         INTEGER NOT NULL,
    numero_comprobante  BIGINT NOT NULL,
    fecha_emision       DATE NOT NULL,
    moneda              VARCHAR(3) NOT NULL DEFAULT 'ARS',
    monto_total         NUMERIC(19,2) NOT NULL,
    estado              VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_internal_invoices_comprobante
        UNIQUE (cuit_emisor, tipo_comprobante, punto_venta, numero_comprobante)
);

CREATE INDEX idx_internal_invoices_fecha_emision
    ON internal_invoices (fecha_emision);

CREATE TABLE ingested_invoices (
    id                  BIGSERIAL PRIMARY KEY,
    batch_id            UUID NOT NULL REFERENCES batch_runs(id) ON DELETE CASCADE,
    line_number         BIGINT NOT NULL,
    cuit_emisor         VARCHAR(11) NOT NULL,
    tipo_comprobante    VARCHAR(10) NOT NULL,
    punto_venta         INTEGER NOT NULL,
    numero_comprobante  BIGINT NOT NULL,
    moneda              VARCHAR(3) NOT NULL,
    monto_total         NUMERIC(19,2) NOT NULL,
    fecha_emision       DATE NOT NULL,
    raw_payload         TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ingested_invoices_batch_comprobante
        UNIQUE (batch_id, cuit_emisor, tipo_comprobante, punto_venta, numero_comprobante)
);

CREATE INDEX idx_ingested_invoices_batch_id
    ON ingested_invoices (batch_id);

CREATE TABLE quarantine_records (
    id                  BIGSERIAL PRIMARY KEY,
    batch_id            UUID NOT NULL REFERENCES batch_runs(id) ON DELETE CASCADE,
    line_number         BIGINT,
    raw_record          TEXT NOT NULL,
    parsed_payload      TEXT,
    error_code          VARCHAR(64) NOT NULL,
    error_message       TEXT NOT NULL,
    status              VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_quarantine_records_batch_status
    ON quarantine_records (batch_id, status);

CREATE TABLE reconciliation_results (
    id                  BIGSERIAL PRIMARY KEY,
    batch_id            UUID NOT NULL REFERENCES batch_runs(id) ON DELETE CASCADE,
    internal_invoice_id BIGINT REFERENCES internal_invoices(id),
    ingested_invoice_id BIGINT REFERENCES ingested_invoices(id),
    cuit_emisor         VARCHAR(11) NOT NULL,
    tipo_comprobante    VARCHAR(10) NOT NULL,
    punto_venta         INTEGER NOT NULL,
    numero_comprobante  BIGINT NOT NULL,
    status              VARCHAR(32) NOT NULL,
    internal_amount     NUMERIC(19,2),
    external_amount     NUMERIC(19,2),
    amount_diff         NUMERIC(19,2),
    internal_currency   VARCHAR(3),
    external_currency   VARCHAR(3),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_reconciliation_results_batch_status
    ON reconciliation_results (batch_id, status);

CREATE INDEX idx_reconciliation_results_batch_cuit
    ON reconciliation_results (batch_id, cuit_emisor);

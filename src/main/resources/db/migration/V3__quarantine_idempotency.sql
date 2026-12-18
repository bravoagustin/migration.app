CREATE UNIQUE INDEX uq_quarantine_records_batch_line_error
    ON quarantine_records (batch_id, line_number, error_code)
    WHERE line_number IS NOT NULL;

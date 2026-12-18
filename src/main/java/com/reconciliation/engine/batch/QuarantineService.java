package com.reconciliation.engine.batch;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuarantineService {

    private final JdbcTemplate jdbcTemplate;

    public QuarantineService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveQuarantineRecord(
            UUID batchId,
            Long lineNumber,
            String rawRecord,
            String errorCode,
            String errorMessage
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO quarantine_records (
                    batch_id,
                    line_number,
                    raw_record,
                    error_code,
                    error_message,
                    status
                ) VALUES (?, ?, ?, ?, ?, 'PENDING')
                ON CONFLICT (batch_id, line_number, error_code) WHERE line_number IS NOT NULL
                DO NOTHING
                """,
                batchId,
                lineNumber,
                rawRecord != null ? rawRecord : "",
                errorCode,
                errorMessage != null ? errorMessage : "Unknown error"
        );
    }
}

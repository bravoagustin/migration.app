package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.BatchStatus;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class BatchRunJobExecutionListener implements JobExecutionListener {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public BatchRunJobExecutionListener(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void beforeJob(JobExecution jobExecution) {
        UUID batchId = extractBatchId(jobExecution);
        if (batchId == null) {
            return;
        }
        jdbcTemplate.update(
                """
                UPDATE batch_runs
                SET status = 'RUNNING',
                    job_execution_id = :jobExecutionId,
                    started_at = COALESCE(started_at, NOW()),
                    error_message = NULL
                WHERE id = :batchId
                """,
                new MapSqlParameterSource()
                        .addValue("batchId", batchId)
                        .addValue("jobExecutionId", jobExecution.getId())
        );
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        UUID batchId = extractBatchId(jobExecution);
        if (batchId == null) {
            return;
        }

        MapSqlParameterSource params = new MapSqlParameterSource("batchId", batchId);

        int validRecords = queryCount(
                "SELECT COUNT(*) FROM ingested_invoices WHERE batch_id = :batchId", params);
        int activeQuarantine = queryCount(
                "SELECT COUNT(*) FROM quarantine_records WHERE batch_id = :batchId AND status IN ('PENDING', 'FIXED')",
                params);
        int totalQuarantine = queryCount(
                "SELECT COUNT(*) FROM quarantine_records WHERE batch_id = :batchId", params);
        int matchedRecords = queryCount(
                "SELECT COUNT(*) FROM reconciliation_results WHERE batch_id = :batchId AND status = 'MATCHED'",
                params);
        int discrepancyRecords = queryCount(
                "SELECT COUNT(*) FROM reconciliation_results WHERE batch_id = :batchId AND status <> 'MATCHED'",
                params);

        int totalRecords = validRecords + activeQuarantine;

        BatchStatus finalStatus;
        String errorMessage = null;
        if (jobExecution.getStatus().isUnsuccessful()) {
            finalStatus = BatchStatus.FAILED;
            errorMessage = jobExecution.getAllFailureExceptions().stream()
                    .map(Throwable::getMessage)
                    .collect(Collectors.joining("; "));
        } else if (activeQuarantine > 0 || totalQuarantine > 0 && activeQuarantine > 0) {
            finalStatus = BatchStatus.COMPLETED_WITH_ERRORS;
        } else {
            finalStatus = BatchStatus.COMPLETED;
        }

        jdbcTemplate.update(
                """
                UPDATE batch_runs
                SET status = :status,
                    job_execution_id = :jobExecutionId,
                    total_records = :totalRecords,
                    valid_records = :validRecords,
                    quarantine_records = :quarantineRecords,
                    matched_records = :matchedRecords,
                    discrepancy_records = :discrepancyRecords,
                    error_message = :errorMessage,
                    finished_at = NOW()
                WHERE id = :batchId
                """,
                params
                        .addValue("status", finalStatus.name())
                        .addValue("jobExecutionId", jobExecution.getId())
                        .addValue("totalRecords", totalRecords)
                        .addValue("validRecords", validRecords)
                        .addValue("quarantineRecords", activeQuarantine)
                        .addValue("matchedRecords", matchedRecords)
                        .addValue("discrepancyRecords", discrepancyRecords)
                        .addValue("errorMessage", errorMessage)
        );
    }

    private UUID extractBatchId(JobExecution jobExecution) {
        String batchIdStr = jobExecution.getJobParameters().getString("batchId");
        return batchIdStr != null ? UUID.fromString(batchIdStr) : null;
    }

    private int queryCount(String sql, MapSqlParameterSource params) {
        Integer count = jdbcTemplate.queryForObject(sql, params, Integer.class);
        return count != null ? count : 0;
    }
}

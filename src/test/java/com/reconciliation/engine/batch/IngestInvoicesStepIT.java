package com.reconciliation.engine.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.BatchStatus;
import com.reconciliation.engine.domain.FileStoragePort;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@SpringBatchTest
@Testcontainers
class IngestInvoicesStepIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JobLauncherTestUtils jobLauncherTestUtils;

    @Autowired
    @Qualifier("invoiceReconciliationJob")
    private Job invoiceReconciliationJob;

    @Autowired
    @Qualifier("jobLauncher")
    private JobLauncher syncJobLauncher;

    @Autowired
    private BatchRunRepository batchRunRepository;

    @Autowired
    private FileStoragePort fileStoragePort;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDb() {
        jobLauncherTestUtils.setJob(invoiceReconciliationJob);
        jobLauncherTestUtils.setJobLauncher(syncJobLauncher);
        jdbcTemplate.execute("TRUNCATE TABLE reconciliation_results, quarantine_records, ingested_invoices, batch_runs CASCADE");
    }

    @Test
    void ingestsValidRowsAndQuarantinesMalformedInvalidCuitNegativeAmountAndDuplicate() throws Exception {
        String csv = """
                cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision
                30-50001091-2,FA,1,10001,ARS,121000.00,2026-11-02
                30709483214,FA,2,20001,ARS,242000.00,2026-11-03
                malformed_line_without_columns
                30500010919,FA,1,10002,ARS,50000.00,2026-11-04
                20201234566,FC,3,30001,ARS,-1500.00,2026-11-05
                30500010912,FA,1,10001,ARS,121000.00,2026-11-02
                """;

        UUID batchId = UUID.randomUUID();
        String storedPath = fileStoragePort.store(
                batchId,
                "mixed.csv",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))
        );

        BatchRun batchRun = new BatchRun();
        batchRun.setId(batchId);
        batchRun.setFilename("mixed.csv");
        batchRun.setFileHashSha256("b".repeat(64));
        batchRun.setStoragePath(storedPath);
        batchRun.setPeriodFrom(LocalDate.of(2026, 11, 1));
        batchRun.setPeriodTo(LocalDate.of(2026, 11, 30));
        batchRun.setStatus(BatchStatus.QUEUED);
        batchRunRepository.save(batchRun);

        JobParameters params = new JobParametersBuilder()
                .addString("batchId", batchId.toString())
                .addString("filePath", storedPath)
                .addString("periodFrom", "2026-11-01")
                .addString("periodTo", "2026-11-30")
                .toJobParameters();

        JobExecution execution = jobLauncherTestUtils.launchStep("ingestInvoicesStep", params);
        assertThat(execution.getExitStatus()).isEqualTo(ExitStatus.COMPLETED);

        Integer validCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ingested_invoices WHERE batch_id = ?",
                Integer.class,
                batchId
        );
        assertThat(validCount).isEqualTo(2);

        List<Map<String, Object>> quarantined = jdbcTemplate.queryForList(
                "SELECT error_code, error_message, line_number FROM quarantine_records WHERE batch_id = ? ORDER BY id",
                batchId
        );
        assertThat(quarantined).hasSize(4);
        assertThat(quarantined)
                .extracting(row -> (String) row.get("error_code"))
                .containsExactlyInAnyOrder(
                        "PARSE_ERROR",
                        "INVALID_CUIT",
                        "INVALID_AMOUNT",
                        "DUPLICATE_INVOICE_IN_BATCH"
                );
    }
}

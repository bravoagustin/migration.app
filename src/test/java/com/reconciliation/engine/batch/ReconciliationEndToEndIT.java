package com.reconciliation.engine.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.FileStoragePort;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@SpringBatchTest
@AutoConfigureMockMvc
@Testcontainers
class ReconciliationEndToEndIT {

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

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void cleanDb() {
        jobLauncherTestUtils.setJob(invoiceReconciliationJob);
        jobLauncherTestUtils.setJobLauncher(syncJobLauncher);
        jdbcTemplate.execute("TRUNCATE TABLE reconciliation_results, quarantine_records, ingested_invoices, batch_runs CASCADE");
    }

    @Test
    void reconcilesAllFiveStatusesRespectsPeriodBoundsAndServesPaginatedApi() throws Exception {
        // Seed V2 has 2026-11-02 (30500010912, FA, 1, 10001, ARS, 121000.00),
        // 2026-11-03 (30709483214, FA, 2, 20001, ARS, 242000.00),
        // 2026-11-04 (20201234566, FC, 3, 30001, ARS, 35000.00),
        // 2026-11-05 (30500010912, FA, 1, 10002, ARS, 60500.50).
        // Period [2026-11-02, 2026-11-05] covers ONLY those 4 internal invoices!
        // The remaining 12 internal invoices in V2 (outside [2026-11-02, 2026-11-05]) MUST NOT appear as MISSING_IN_EXTERNAL.
        String csv = """
                cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision
                30500010912,FA,1,10001,ARS,121000.00,2026-11-02
                30709483214,FA,2,20001,ARS,250000.00,2026-11-03
                20201234566,FC,3,30001,USD,35000.00,2026-11-04
                33693450239,FA,9,99999,ARS,50000.00,2026-11-05
                30500010919,FA,1,88888,ARS,1000.00,2026-11-05
                """;
        // Notice:
        // - 10001 -> MATCHED
        // - 20001 -> AMOUNT_MISMATCH (diff +8000.00)
        // - 30001 -> CURRENCY_MISMATCH
        // - 99999 -> MISSING_IN_INTERNAL
        // - 10002 (internal 2026-11-05) -> MISSING_IN_EXTERNAL
        // - 88888 -> quarantined (INVALID_CUIT)

        UUID batchId = UUID.randomUUID();
        String storedPath = fileStoragePort.store(
                batchId,
                "e2e.csv",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))
        );

        BatchRun batchRun = new BatchRun();
        batchRun.setId(batchId);
        batchRun.setFilename("e2e.csv");
        batchRun.setFileHashSha256("c".repeat(64));
        batchRun.setStoragePath(storedPath);
        batchRun.setPeriodFrom(LocalDate.of(2026, 11, 2));
        batchRun.setPeriodTo(LocalDate.of(2026, 11, 5));
        batchRun.setStatus(com.reconciliation.engine.domain.BatchStatus.QUEUED);
        batchRunRepository.save(batchRun);

        JobParameters params = new JobParametersBuilder()
                .addString("batchId", batchId.toString())
                .addString("filePath", storedPath)
                .addString("periodFrom", "2026-11-02")
                .addString("periodTo", "2026-11-05")
                .toJobParameters();

        JobExecution execution = jobLauncherTestUtils.launchJob(params);
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        List<Map<String, Object>> results = jdbcTemplate.queryForList(
                "SELECT status, amount_diff FROM reconciliation_results WHERE batch_id = ?",
                batchId
        );
        assertThat(results).hasSize(5);
        assertThat(results)
                .extracting(r -> (String) r.get("status"))
                .containsExactlyInAnyOrder(
                        "MATCHED",
                        "AMOUNT_MISMATCH",
                        "CURRENCY_MISMATCH",
                        "MISSING_IN_INTERNAL",
                        "MISSING_IN_EXTERNAL"
                );

        mockMvc.perform(get("/api/v1/batches/{batchId}", batchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED_WITH_ERRORS"))
                .andExpect(jsonPath("$.validRecords").value(4))
                .andExpect(jsonPath("$.quarantineRecords").value(1))
                .andExpect(jsonPath("$.matchedRecords").value(1))
                .andExpect(jsonPath("$.discrepancyRecords").value(4));

        mockMvc.perform(get("/api/v1/batches/{batchId}/reconciliations", batchId)
                        .param("status", "AMOUNT_MISMATCH")
                        .param("cuitEmisor", "30-70948321-4")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].amountDiff").value(8000.00));

        mockMvc.perform(get("/api/v1/batches/{batchId}/quarantine", batchId)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].errorCode").value("INVALID_CUIT"));
    }
}

package com.reconciliation.engine.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class QuarantineReprocessCycleIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDb() {
        jdbcTemplate.execute("TRUNCATE TABLE reconciliation_results, quarantine_records, ingested_invoices, batch_runs CASCADE");
    }

    @Test
    void fullCycleUploadErrorFixQuarantineAndReprocessToMatchedWithoutDuplicates() throws Exception {
        // Period [2026-11-02, 2026-11-02] has exactly 1 internal invoice in V2:
        // ('30500010912', 'FA', 1, 10001, '2026-11-02', 'ARS', 121000.00)
        // Upload CSV with invalid CUIT '30500010919' for that invoice.
        String csv = """
                cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision
                30500010919,FA,1,10001,ARS,121000.00,2026-11-02
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "cycle.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-02")
                        .param("periodTo", "2026-11-02"))
                .andExpect(status().isAccepted())
                .andReturn();

        UUID batchId = UUID.fromString(
                objectMapper.readTree(uploadResult.getResponse().getContentAsString()).get("batchId").asText()
        );

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mockMvc.perform(get("/api/v1/batches/{batchId}", batchId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("COMPLETED_WITH_ERRORS"))
                        .andExpect(jsonPath("$.quarantineRecords").value(1))
                        .andExpect(jsonPath("$.discrepancyRecords").value(1))
        );

        MvcResult quarantineResult = mockMvc.perform(get("/api/v1/batches/{batchId}/quarantine", batchId)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode quarantinePage = objectMapper.readTree(quarantineResult.getResponse().getContentAsString());
        long recordId = quarantinePage.get("content").get(0).get("id").asLong();

        String fixBody = """
                {
                  "cuitEmisor": "30-50001091-2",
                  "tipoComprobante": "FA",
                  "puntoVenta": 1,
                  "numeroComprobante": 10001,
                  "moneda": "ARS",
                  "montoTotal": 121000.00,
                  "fechaEmision": "2026-11-02"
                }
                """;

        mockMvc.perform(patch("/api/v1/quarantine/{recordId}", recordId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FIXED"));

        mockMvc.perform(post("/api/v1/batches/{batchId}/quarantine/reprocess", batchId))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("REPROCESSING"));

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mockMvc.perform(get("/api/v1/batches/{batchId}", batchId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.validRecords").value(1))
                        .andExpect(jsonPath("$.quarantineRecords").value(0))
                        .andExpect(jsonPath("$.matchedRecords").value(1))
                        .andExpect(jsonPath("$.discrepancyRecords").value(0))
        );

        Integer reconciliationRowCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM reconciliation_results WHERE batch_id = ?",
                Integer.class,
                batchId
        );
        assertThat(reconciliationRowCount).isEqualTo(1);

        String finalQuarantineStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM quarantine_records WHERE id = ?",
                String.class,
                recordId
        );
        assertThat(finalQuarantineStatus).isEqualTo("REPROCESSED");
    }
}

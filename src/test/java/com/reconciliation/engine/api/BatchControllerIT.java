package com.reconciliation.engine.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.BatchStatus;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BatchControllerIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BatchRunRepository batchRunRepository;

    @BeforeEach
    void cleanDb() {
        batchRunRepository.deleteAll();
    }

    @Test
    void uploadValidCsvReturns202AndLocationAndDuplicateHashReturns409() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "november.csv",
                "text/csv",
                "cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision\n"
                        .getBytes(StandardCharsets.UTF_8)
        );

        MvcResult result = mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-11-30"))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn();

        String location = result.getResponse().getHeader("Location");
        assertThat(location).startsWith("/api/v1/batches/");

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-11-30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.batchId").isNotEmpty());
    }

    @Test
    void overlappingPeriodWithInProgressBatchReturns409() throws Exception {
        BatchRun running = new BatchRun();
        running.setId(UUID.randomUUID());
        running.setFilename("in_progress.csv");
        running.setFileHashSha256("a".repeat(64));
        running.setStoragePath("/tmp/in_progress.csv");
        running.setPeriodFrom(LocalDate.of(2026, 11, 1));
        running.setPeriodTo(LocalDate.of(2026, 11, 15));
        running.setStatus(BatchStatus.RUNNING);
        batchRunRepository.save(running);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "second.csv",
                "text/csv",
                "different-content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-10")
                        .param("periodTo", "2026-11-20"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflictingBatchId").value(running.getId().toString()));
    }

    @Test
    void invalidParametersReturn400ProblemDetail() throws Exception {
        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "not-a-csv.txt",
                "text/plain",
                "data".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(txtFile)
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-11-30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Batch Request"));
    }
}

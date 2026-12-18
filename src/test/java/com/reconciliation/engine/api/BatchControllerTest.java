package com.reconciliation.engine.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reconciliation.engine.domain.QuarantineStatus;
import com.reconciliation.engine.domain.ReconciliationStatus;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BatchController.class)
@Import(GlobalExceptionHandler.class)
class BatchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BatchIngestionService batchIngestionService;

    @MockitoBean
    private BatchQueryService batchQueryService;

    @MockitoBean
    private QuarantineManagementService quarantineManagementService;

    @Test
    void uploadValidCsvReturns202WithLocation() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(batchIngestionService.ingest(any(), eq(LocalDate.of(2026, 11, 1)), eq(LocalDate.of(2026, 11, 30))))
                .thenReturn(new BatchResponse(batchId, "QUEUED"));

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "invoices.csv",
                "text/csv",
                "cuit_emisor,tipo_comprobante\n".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-11-30"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/v1/batches/" + batchId))
                .andExpect(jsonPath("$.batchId").value(batchId.toString()))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void duplicateHashReturns409ProblemDetailWithExistingBatchId() throws Exception {
        UUID existingBatchId = UUID.randomUUID();
        when(batchIngestionService.ingest(any(), any(), any()))
                .thenThrow(new DuplicateBatchException(existingBatchId));

        MockMultipartFile file = new MockMultipartFile(
                "file", "dup.csv", "text/csv", "data".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-01")
                        .param("periodTo", "2026-11-30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Duplicate Batch File"))
                .andExpect(jsonPath("$.batchId").value(existingBatchId.toString()));
    }

    @Test
    void overlappingPeriodReturns409ProblemDetail() throws Exception {
        UUID conflictingId = UUID.randomUUID();
        when(batchIngestionService.ingest(any(), any(), any()))
                .thenThrow(new OverlappingPeriodException(
                        conflictingId, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)));

        MockMultipartFile file = new MockMultipartFile(
                "file", "overlap.csv", "text/csv", "data".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-10")
                        .param("periodTo", "2026-11-20"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Overlapping Batch Period"))
                .andExpect(jsonPath("$.conflictingBatchId").value(conflictingId.toString()));
    }

    @Test
    void invalidRequestReturns400ProblemDetail() throws Exception {
        when(batchIngestionService.ingest(any(), any(), any()))
                .thenThrow(new InvalidBatchRequestException("periodFrom must be less than or equal to periodTo"));

        MockMultipartFile file = new MockMultipartFile(
                "file", "bad.csv", "text/csv", "data".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/batches")
                        .file(file)
                        .param("periodFrom", "2026-11-30")
                        .param("periodTo", "2026-11-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Batch Request"));
    }

    @Test
    void getBatchReturnsDetailAnd404WhenNotFound() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(batchQueryService.getBatch(batchId)).thenReturn(new BatchDetailResponse(
                batchId, 10L, "invoices.csv", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                "COMPLETED", 5, 5, 0, 4, 1, null, Instant.now(), Instant.now(), Instant.now()
        ));

        mockMvc.perform(get("/api/v1/batches/{batchId}", batchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batchId.toString()))
                .andExpect(jsonPath("$.matchedRecords").value(4));

        UUID missingId = UUID.randomUUID();
        when(batchQueryService.getBatch(missingId)).thenThrow(new ResourceNotFoundException("Batch not found"));
        mockMvc.perform(get("/api/v1/batches/{batchId}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    void getReconciliationsAndQuarantineSupportFiltersAndPagination() throws Exception {
        UUID batchId = UUID.randomUUID();
        ReconciliationResultResponse row = new ReconciliationResultResponse(
                1L, batchId, 10L, 20L, "30500010912", "FA", 1, 10001L,
                "MATCHED", new BigDecimal("121000.00"), new BigDecimal("121000.00"),
                new BigDecimal("0.00"), "ARS", "ARS", Instant.now()
        );
        when(batchQueryService.getReconciliations(
                eq(batchId), eq(ReconciliationStatus.MATCHED), eq("30500010912"), any()))
                .thenReturn(new PageImpl<>(List.of(row), PageRequest.of(0, 10), 1));

        mockMvc.perform(get("/api/v1/batches/{batchId}/reconciliations", batchId)
                        .param("status", "MATCHED")
                        .param("cuitEmisor", "30500010912")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("MATCHED"))
                .andExpect(jsonPath("$.totalElements").value(1));

        QuarantineRecordResponse qRow = new QuarantineRecordResponse(
                1L, batchId, 3L, "bad-line", null, "PARSE_ERROR", "bad format",
                "PENDING", Instant.now(), Instant.now()
        );
        when(batchQueryService.getQuarantineRecords(eq(batchId), eq(QuarantineStatus.PENDING), any()))
                .thenReturn(new PageImpl<>(List.of(qRow), PageRequest.of(0, 10), 1));

        mockMvc.perform(get("/api/v1/batches/{batchId}/quarantine", batchId)
                        .param("status", "PENDING")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].errorCode").value("PARSE_ERROR"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void reprocessQuarantineReturns202And409WhenNoFixedRecords() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(quarantineManagementService.reprocessBatch(batchId))
                .thenReturn(new BatchResponse(batchId, "REPROCESSING"));

        mockMvc.perform(post("/api/v1/batches/{batchId}/quarantine/reprocess", batchId))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/v1/batches/" + batchId))
                .andExpect(jsonPath("$.status").value("REPROCESSING"));

        UUID emptyBatch = UUID.randomUUID();
        when(quarantineManagementService.reprocessBatch(emptyBatch))
                .thenThrow(new QuarantineStateConflictException("No FIXED quarantine records found"));

        mockMvc.perform(post("/api/v1/batches/{batchId}/quarantine/reprocess", emptyBatch))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Quarantine State Conflict"));
    }

    @Test
    void listBatchesReturnsPagedBatches() throws Exception {
        UUID batchId = UUID.randomUUID();
        BatchDetailResponse detail = new BatchDetailResponse(
                batchId, 1L, "sample.csv", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                "COMPLETED", 4, 4, 0, 3, 1, null, Instant.now(), Instant.now(), Instant.now()
        );
        when(batchQueryService.listBatches(any())).thenReturn(new PageImpl<>(List.of(detail), PageRequest.of(0, 15), 1));

        mockMvc.perform(get("/api/v1/batches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].batchId").value(batchId.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}

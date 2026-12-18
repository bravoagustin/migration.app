package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.QuarantineStatus;
import com.reconciliation.engine.domain.ReconciliationStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/batches")
@Tag(name = "Batches", description = "Ingesta y gestión de lotes de facturas")
public class BatchController {

    private final BatchIngestionService batchIngestionService;
    private final BatchQueryService batchQueryService;
    private final QuarantineManagementService quarantineManagementService;

    public BatchController(
            BatchIngestionService batchIngestionService,
            BatchQueryService batchQueryService,
            QuarantineManagementService quarantineManagementService
    ) {
        this.batchIngestionService = batchIngestionService;
        this.batchQueryService = batchQueryService;
        this.quarantineManagementService = quarantineManagementService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Subir CSV de facturas y disparar conciliación asíncrona")
    public ResponseEntity<BatchResponse> uploadBatch(
            @RequestPart("file") MultipartFile file,
            @RequestParam("periodFrom") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @RequestParam("periodTo") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo
    ) {
        BatchResponse response = batchIngestionService.ingest(file, periodFrom, periodTo);
        URI location = URI.create("/api/v1/batches/" + response.batchId());
        return ResponseEntity.accepted().location(location).body(response);
    }

    @GetMapping
    @Operation(summary = "Listar lotes ordenados por fecha de creación")
    public Page<BatchDetailResponse> listBatches(
            @PageableDefault(size = 15, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return batchQueryService.listBatches(pageable);
    }

    @GetMapping("/{batchId}")
    @Operation(summary = "Consultar estado y métricas de un lote")
    public BatchDetailResponse getBatch(@PathVariable UUID batchId) {
        return batchQueryService.getBatch(batchId);
    }

    @GetMapping("/{batchId}/reconciliations")
    @Operation(summary = "Listar resultados de conciliación paginados y filtrables")
    public Page<ReconciliationResultResponse> getReconciliations(
            @PathVariable UUID batchId,
            @RequestParam(required = false) ReconciliationStatus status,
            @RequestParam(required = false) String cuitEmisor,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return batchQueryService.getReconciliations(batchId, status, cuitEmisor, pageable);
    }

    @GetMapping("/{batchId}/quarantine")
    @Operation(summary = "Listar registros en cuarentena paginados y filtrables por estado")
    public Page<QuarantineRecordResponse> getQuarantineRecords(
            @PathVariable UUID batchId,
            @RequestParam(required = false) QuarantineStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return batchQueryService.getQuarantineRecords(batchId, status, pageable);
    }

    @PostMapping("/{batchId}/quarantine/reprocess")
    @Operation(summary = "Reprocesar registros FIXED en cuarentena y reconsolidar el lote")
    public ResponseEntity<BatchResponse> reprocessQuarantine(@PathVariable UUID batchId) {
        BatchResponse response = quarantineManagementService.reprocessBatch(batchId);
        URI location = URI.create("/api/v1/batches/" + batchId);
        return ResponseEntity.accepted().location(location).body(response);
    }
}

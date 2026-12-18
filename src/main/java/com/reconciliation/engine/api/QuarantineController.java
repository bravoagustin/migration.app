package com.reconciliation.engine.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/quarantine")
@Tag(name = "Quarantine", description = "Corrección y gestión de registros en cuarentena")
public class QuarantineController {

    private final QuarantineManagementService quarantineManagementService;

    public QuarantineController(QuarantineManagementService quarantineManagementService) {
        this.quarantineManagementService = quarantineManagementService;
    }

    @PatchMapping("/{recordId}")
    @Operation(summary = "Corregir un registro en cuarentena en estado PENDING y marcarlo como FIXED")
    public QuarantineRecordResponse fixQuarantineRecord(
            @PathVariable Long recordId,
            @RequestBody FixQuarantineRecordRequest request
    ) {
        return quarantineManagementService.fixRecord(recordId, request);
    }
}

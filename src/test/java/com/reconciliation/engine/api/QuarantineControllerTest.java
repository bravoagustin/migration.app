package com.reconciliation.engine.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reconciliation.engine.domain.InvoiceValidationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(QuarantineController.class)
@Import(GlobalExceptionHandler.class)
class QuarantineControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuarantineManagementService quarantineManagementService;

    private static final String VALID_BODY = """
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

    @Test
    void patchPendingRecordReturns200Fixed() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(quarantineManagementService.fixRecord(eq(1L), any(FixQuarantineRecordRequest.class)))
                .thenReturn(new QuarantineRecordResponse(
                        1L, batchId, 2L, "raw", "{\"cuitEmisor\":\"30500010912\"}",
                        "INVALID_CUIT", "bad", "FIXED", Instant.now(), Instant.now()
                ));

        mockMvc.perform(patch("/api/v1/quarantine/{recordId}", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FIXED"));
    }

    @Test
    void patchNonPendingRecordReturns409Conflict() throws Exception {
        when(quarantineManagementService.fixRecord(eq(2L), any()))
                .thenThrow(new QuarantineStateConflictException("Not PENDING"));

        mockMvc.perform(patch("/api/v1/quarantine/{recordId}", 2L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Quarantine State Conflict"));
    }

    @Test
    void patchWithInvalidInvoiceDataReturns400ProblemDetail() throws Exception {
        when(quarantineManagementService.fixRecord(eq(3L), any()))
                .thenThrow(new InvoiceValidationException("INVALID_CUIT", "Invalid CUIT"));

        mockMvc.perform(patch("/api/v1/quarantine/{recordId}", 3L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CUIT"));
    }
}

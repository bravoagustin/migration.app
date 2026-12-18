package com.reconciliation.engine.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record IngestedInvoiceRow(
        UUID batchId,
        long lineNumber,
        String cuitEmisor,
        String tipoComprobante,
        int puntoVenta,
        long numeroComprobante,
        String moneda,
        BigDecimal montoTotal,
        LocalDate fechaEmision,
        String rawPayload
) {
}

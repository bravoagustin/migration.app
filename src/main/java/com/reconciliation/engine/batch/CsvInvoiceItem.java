package com.reconciliation.engine.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CsvInvoiceItem(
        UUID batchId,
        long lineNumber,
        String cuitEmisor,
        String tipoComprobante,
        Integer puntoVenta,
        Long numeroComprobante,
        String moneda,
        BigDecimal montoTotal,
        LocalDate fechaEmision,
        String rawLine
) {
}

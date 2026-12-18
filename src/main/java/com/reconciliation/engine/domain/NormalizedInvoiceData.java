package com.reconciliation.engine.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NormalizedInvoiceData(
        String cuitEmisor,
        String tipoComprobante,
        int puntoVenta,
        long numeroComprobante,
        String moneda,
        BigDecimal montoTotal,
        LocalDate fechaEmision
) {
}

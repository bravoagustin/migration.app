package com.reconciliation.engine.api;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FixQuarantineRecordRequest(
        String cuitEmisor,
        String tipoComprobante,
        Integer puntoVenta,
        Long numeroComprobante,
        String moneda,
        BigDecimal montoTotal,
        LocalDate fechaEmision
) {
}

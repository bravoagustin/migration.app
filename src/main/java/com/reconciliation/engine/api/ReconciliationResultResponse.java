package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.ReconciliationResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ReconciliationResultResponse(
        Long id,
        UUID batchId,
        Long internalInvoiceId,
        Long ingestedInvoiceId,
        String cuitEmisor,
        String tipoComprobante,
        int puntoVenta,
        long numeroComprobante,
        String status,
        BigDecimal internalAmount,
        BigDecimal externalAmount,
        BigDecimal amountDiff,
        String internalCurrency,
        String externalCurrency,
        Instant createdAt
) {
    public static ReconciliationResultResponse from(ReconciliationResult entity) {
        return new ReconciliationResultResponse(
                entity.getId(),
                entity.getBatchId(),
                entity.getInternalInvoiceId(),
                entity.getIngestedInvoiceId(),
                entity.getCuitEmisor(),
                entity.getTipoComprobante(),
                entity.getPuntoVenta(),
                entity.getNumeroComprobante(),
                entity.getStatus().name(),
                entity.getInternalAmount(),
                entity.getExternalAmount(),
                entity.getAmountDiff(),
                entity.getInternalCurrency(),
                entity.getExternalCurrency(),
                entity.getCreatedAt()
        );
    }
}

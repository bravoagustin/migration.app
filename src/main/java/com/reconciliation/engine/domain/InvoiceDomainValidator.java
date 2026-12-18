package com.reconciliation.engine.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class InvoiceDomainValidator {

    private static final Set<String> VALID_COMPROBANTE_TYPES = Set.of("FA", "FB", "FC", "NCA", "NCB");
    private static final Set<String> VALID_CURRENCIES = Set.of("ARS", "USD");

    public NormalizedInvoiceData validateAndNormalize(
            String rawCuit,
            String rawTipoComprobante,
            Integer puntoVenta,
            Long numeroComprobante,
            String rawMoneda,
            BigDecimal montoTotal,
            LocalDate fechaEmision
    ) {
        String normalizedCuit = CuitValidator.normalize(rawCuit);
        if (!CuitValidator.isValid(normalizedCuit)) {
            throw new InvoiceValidationException("INVALID_CUIT", "Invalid CUIT check digit or format: " + rawCuit);
        }

        String tipoComprobante = rawTipoComprobante == null ? "" : rawTipoComprobante.trim().toUpperCase();
        if (!VALID_COMPROBANTE_TYPES.contains(tipoComprobante)) {
            throw new InvoiceValidationException(
                    "INVALID_COMPROBANTE_TYPE",
                    "Unsupported tipo_comprobante: " + rawTipoComprobante
            );
        }

        if (puntoVenta == null || puntoVenta <= 0) {
            throw new InvoiceValidationException(
                    "INVALID_PUNTO_VENTA",
                    "punto_venta must be greater than 0: " + puntoVenta
            );
        }

        if (numeroComprobante == null || numeroComprobante <= 0) {
            throw new InvoiceValidationException(
                    "INVALID_NUMERO_COMPROBANTE",
                    "numero_comprobante must be greater than 0: " + numeroComprobante
            );
        }

        String moneda = rawMoneda == null ? "" : rawMoneda.trim().toUpperCase();
        if (!VALID_CURRENCIES.contains(moneda)) {
            throw new InvoiceValidationException("INVALID_CURRENCY", "Unsupported moneda: " + rawMoneda);
        }

        if (montoTotal == null || montoTotal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvoiceValidationException(
                    "INVALID_AMOUNT",
                    "monto_total must be greater than 0: " + montoTotal
            );
        }

        if (fechaEmision == null) {
            throw new InvoiceValidationException("INVALID_DATE", "fecha_emision is required");
        }

        return new NormalizedInvoiceData(
                normalizedCuit,
                tipoComprobante,
                puntoVenta,
                numeroComprobante,
                moneda,
                montoTotal,
                fechaEmision
        );
    }
}

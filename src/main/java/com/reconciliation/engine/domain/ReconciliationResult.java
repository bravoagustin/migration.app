package com.reconciliation.engine.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "reconciliation_results")
@Getter
@Setter
@NoArgsConstructor
public class ReconciliationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "internal_invoice_id")
    private Long internalInvoiceId;

    @Column(name = "ingested_invoice_id")
    private Long ingestedInvoiceId;

    @Column(name = "cuit_emisor", nullable = false, length = 11)
    private String cuitEmisor;

    @Column(name = "tipo_comprobante", nullable = false, length = 10)
    private String tipoComprobante;

    @Column(name = "punto_venta", nullable = false)
    private int puntoVenta;

    @Column(name = "numero_comprobante", nullable = false)
    private long numeroComprobante;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ReconciliationStatus status;

    @Column(name = "internal_amount", precision = 19, scale = 2)
    private BigDecimal internalAmount;

    @Column(name = "external_amount", precision = 19, scale = 2)
    private BigDecimal externalAmount;

    @Column(name = "amount_diff", precision = 19, scale = 2)
    private BigDecimal amountDiff;

    @Column(name = "internal_currency", length = 3)
    private String internalCurrency;

    @Column(name = "external_currency", length = 3)
    private String externalCurrency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

package com.reconciliation.engine.batch;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ReconcileInvoicesTasklet implements Tasklet {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public ReconcileInvoicesTasklet(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        var jobParams = chunkContext.getStepContext().getJobParameters();
        UUID batchId = UUID.fromString((String) jobParams.get("batchId"));
        LocalDate periodFrom = LocalDate.parse((String) jobParams.get("periodFrom"));
        LocalDate periodTo = LocalDate.parse((String) jobParams.get("periodTo"));

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("batchId", batchId)
                .addValue("periodFrom", periodFrom)
                .addValue("periodTo", periodTo);

        jdbcTemplate.update("DELETE FROM reconciliation_results WHERE batch_id = :batchId", params);

        jdbcTemplate.update(
                """
                WITH ext AS (
                    SELECT *
                    FROM ingested_invoices
                    WHERE batch_id = :batchId
                ),
                intl AS (
                    SELECT *
                    FROM internal_invoices
                    WHERE fecha_emision BETWEEN :periodFrom AND :periodTo
                )
                INSERT INTO reconciliation_results (
                    batch_id,
                    internal_invoice_id,
                    ingested_invoice_id,
                    cuit_emisor,
                    tipo_comprobante,
                    punto_venta,
                    numero_comprobante,
                    status,
                    internal_amount,
                    external_amount,
                    amount_diff,
                    internal_currency,
                    external_currency
                )
                SELECT
                    :batchId,
                    intl.id,
                    ext.id,
                    COALESCE(ext.cuit_emisor, intl.cuit_emisor),
                    COALESCE(ext.tipo_comprobante, intl.tipo_comprobante),
                    COALESCE(ext.punto_venta, intl.punto_venta),
                    COALESCE(ext.numero_comprobante, intl.numero_comprobante),
                    CASE
                        WHEN intl.id IS NULL THEN 'MISSING_IN_INTERNAL'
                        WHEN ext.id IS NULL THEN 'MISSING_IN_EXTERNAL'
                        WHEN ext.moneda <> intl.moneda THEN 'CURRENCY_MISMATCH'
                        WHEN ext.monto_total <> intl.monto_total THEN 'AMOUNT_MISMATCH'
                        ELSE 'MATCHED'
                    END,
                    intl.monto_total,
                    ext.monto_total,
                    CASE
                        WHEN intl.id IS NOT NULL AND ext.id IS NOT NULL AND ext.moneda = intl.moneda
                            THEN ext.monto_total - intl.monto_total
                        ELSE NULL
                    END,
                    intl.moneda,
                    ext.moneda
                FROM ext
                FULL OUTER JOIN intl
                    ON ext.cuit_emisor = intl.cuit_emisor
                   AND ext.tipo_comprobante = intl.tipo_comprobante
                   AND ext.punto_venta = intl.punto_venta
                   AND ext.numero_comprobante = intl.numero_comprobante
                """,
                params
        );

        return RepeatStatus.FINISHED;
    }
}

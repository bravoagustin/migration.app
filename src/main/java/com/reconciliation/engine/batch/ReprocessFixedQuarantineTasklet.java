package com.reconciliation.engine.batch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconciliation.engine.domain.NormalizedInvoiceData;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ReprocessFixedQuarantineTasklet implements Tasklet {

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public ReprocessFixedQuarantineTasklet(
            NamedParameterJdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        UUID batchId = UUID.fromString((String) chunkContext.getStepContext().getJobParameters().get("batchId"));

        List<Map<String, Object>> fixedRecords = jdbcTemplate.queryForList(
                """
                SELECT id, line_number, raw_record, parsed_payload
                FROM quarantine_records
                WHERE batch_id = :batchId AND status = 'FIXED'
                ORDER BY id
                """,
                new MapSqlParameterSource("batchId", batchId)
        );

        for (Map<String, Object> row : fixedRecords) {
            Long id = ((Number) row.get("id")).longValue();
            Long lineNumber = row.get("line_number") != null ? ((Number) row.get("line_number")).longValue() : 0L;
            String rawRecord = (String) row.get("raw_record");
            String parsedPayload = (String) row.get("parsed_payload");

            NormalizedInvoiceData data = objectMapper.readValue(parsedPayload, NormalizedInvoiceData.class);

            jdbcTemplate.update(
                    """
                    INSERT INTO ingested_invoices (
                        batch_id,
                        line_number,
                        cuit_emisor,
                        tipo_comprobante,
                        punto_venta,
                        numero_comprobante,
                        moneda,
                        monto_total,
                        fecha_emision,
                        raw_payload
                    ) VALUES (
                        :batchId,
                        :lineNumber,
                        :cuitEmisor,
                        :tipoComprobante,
                        :puntoVenta,
                        :numeroComprobante,
                        :moneda,
                        :montoTotal,
                        :fechaEmision,
                        :rawPayload
                    )
                    ON CONFLICT (batch_id, cuit_emisor, tipo_comprobante, punto_venta, numero_comprobante)
                    DO NOTHING
                    """,
                    new MapSqlParameterSource()
                            .addValue("batchId", batchId)
                            .addValue("lineNumber", lineNumber)
                            .addValue("cuitEmisor", data.cuitEmisor())
                            .addValue("tipoComprobante", data.tipoComprobante())
                            .addValue("puntoVenta", data.puntoVenta())
                            .addValue("numeroComprobante", data.numeroComprobante())
                            .addValue("moneda", data.moneda())
                            .addValue("montoTotal", data.montoTotal())
                            .addValue("fechaEmision", data.fechaEmision())
                            .addValue("rawPayload", rawRecord)
            );

            jdbcTemplate.update(
                    """
                    UPDATE quarantine_records
                    SET status = 'REPROCESSED',
                        updated_at = NOW()
                    WHERE id = :id
                    """,
                    new MapSqlParameterSource("id", id)
            );
        }

        return RepeatStatus.FINISHED;
    }
}

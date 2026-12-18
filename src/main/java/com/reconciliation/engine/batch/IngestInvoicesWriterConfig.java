package com.reconciliation.engine.batch;

import javax.sql.DataSource;
import org.springframework.batch.item.database.BeanPropertyItemSqlParameterSourceProvider;
import org.springframework.batch.item.database.JdbcBatchItemWriter;
import org.springframework.batch.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IngestInvoicesWriterConfig {

    @Bean
    public JdbcBatchItemWriter<IngestedInvoiceRow> ingestInvoicesWriter(DataSource dataSource) {
        return new JdbcBatchItemWriterBuilder<IngestedInvoiceRow>()
                .dataSource(dataSource)
                .sql("""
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
                        """)
                .itemSqlParameterSourceProvider(new BeanPropertyItemSqlParameterSourceProvider<>())
                .build();
    }
}

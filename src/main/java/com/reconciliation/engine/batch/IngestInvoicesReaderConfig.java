package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.FileStoragePort;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.LineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.item.file.transform.FieldSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IngestInvoicesReaderConfig {

    @Bean
    @StepScope
    public FlatFileItemReader<CsvInvoiceItem> ingestInvoicesReader(
            FileStoragePort fileStoragePort,
            @Value("#{jobParameters['filePath']}") String filePath,
            @Value("#{jobParameters['batchId']}") String batchIdStr
    ) {
        UUID batchId = UUID.fromString(batchIdStr);

        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer(",");
        tokenizer.setNames(
                "cuit_emisor",
                "tipo_comprobante",
                "punto_venta",
                "numero_comprobante",
                "moneda",
                "monto_total",
                "fecha_emision"
        );
        tokenizer.setStrict(true);

        LineMapper<CsvInvoiceItem> lineMapper = (line, lineNumber) -> {
            try {
                FieldSet fs = tokenizer.tokenize(line);
                String cuit = fs.readString("cuit_emisor");
                String tipo = fs.readString("tipo_comprobante");
                Integer puntoVenta = Integer.valueOf(fs.readString("punto_venta").trim());
                Long numero = Long.valueOf(fs.readString("numero_comprobante").trim());
                String moneda = fs.readString("moneda");
                BigDecimal monto = new BigDecimal(fs.readString("monto_total").trim());
                LocalDate fecha = LocalDate.parse(fs.readString("fecha_emision").trim());

                return new CsvInvoiceItem(
                        batchId,
                        lineNumber,
                        cuit,
                        tipo,
                        puntoVenta,
                        numero,
                        moneda,
                        monto,
                        fecha,
                        line
                );
            } catch (Exception ex) {
                throw new FlatFileParseException("Failed to parse CSV line " + lineNumber, ex, line, lineNumber);
            }
        };

        FlatFileItemReader<CsvInvoiceItem> reader = new FlatFileItemReader<>();
        reader.setName("ingestInvoicesReader");
        reader.setResource(fileStoragePort.loadAsResource(filePath));
        reader.setLinesToSkip(1);
        reader.setLineMapper(lineMapper);
        return reader;
    }
}

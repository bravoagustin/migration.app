package com.reconciliation.engine.batch;

import com.reconciliation.engine.domain.InvoiceValidationException;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.database.JdbcBatchItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class ReconciliationJobConfig {

    private static final int CHUNK_SIZE = 500;

    @Bean
    public Step ingestInvoicesStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FlatFileItemReader<CsvInvoiceItem> ingestInvoicesReader,
            InvoiceValidationProcessor invoiceValidationProcessor,
            JdbcBatchItemWriter<IngestedInvoiceRow> ingestInvoicesWriter,
            InvoiceIngestionSkipPolicy invoiceIngestionSkipPolicy,
            QuarantineSkipListener quarantineSkipListener
    ) {
        return new StepBuilder("ingestInvoicesStep", jobRepository)
                .<CsvInvoiceItem, IngestedInvoiceRow>chunk(CHUNK_SIZE, transactionManager)
                .reader(ingestInvoicesReader)
                .processor(invoiceValidationProcessor)
                .writer(ingestInvoicesWriter)
                .faultTolerant()
                .skipPolicy(invoiceIngestionSkipPolicy)
                .noRetry(FlatFileParseException.class)
                .noRetry(InvoiceValidationException.class)
                .listener(quarantineSkipListener)
                .build();
    }

    @Bean
    public Step reconcileInvoicesStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            ReconcileInvoicesTasklet reconcileInvoicesTasklet
    ) {
        return new StepBuilder("reconcileInvoicesStep", jobRepository)
                .tasklet(reconcileInvoicesTasklet, transactionManager)
                .build();
    }

    @Bean(name = "invoiceReconciliationJob")
    public Job invoiceReconciliationJob(
            JobRepository jobRepository,
            BatchRunJobExecutionListener batchRunJobExecutionListener,
            Step ingestInvoicesStep,
            Step reconcileInvoicesStep
    ) {
        return new JobBuilder("invoiceReconciliationJob", jobRepository)
                .listener(batchRunJobExecutionListener)
                .start(ingestInvoicesStep)
                .next(reconcileInvoicesStep)
                .build();
    }
}

package com.reconciliation.engine.batch;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class ReprocessQuarantineJobConfig {

    @Bean
    public Step reprocessFixedQuarantineStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            ReprocessFixedQuarantineTasklet reprocessFixedQuarantineTasklet
    ) {
        return new StepBuilder("reprocessFixedQuarantineStep", jobRepository)
                .tasklet(reprocessFixedQuarantineTasklet, transactionManager)
                .build();
    }

    @Bean(name = "reprocessQuarantineJob")
    public Job reprocessQuarantineJob(
            JobRepository jobRepository,
            BatchRunJobExecutionListener batchRunJobExecutionListener,
            Step reprocessFixedQuarantineStep,
            Step reconcileInvoicesStep
    ) {
        return new JobBuilder("reprocessQuarantineJob", jobRepository)
                .listener(batchRunJobExecutionListener)
                .start(reprocessFixedQuarantineStep)
                .next(reconcileInvoicesStep)
                .build();
    }
}

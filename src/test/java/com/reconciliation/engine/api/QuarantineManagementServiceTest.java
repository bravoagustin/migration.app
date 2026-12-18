package com.reconciliation.engine.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.InvoiceDomainValidator;
import com.reconciliation.engine.domain.QuarantineRecord;
import com.reconciliation.engine.domain.QuarantineRecordRepository;
import com.reconciliation.engine.domain.QuarantineStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.launch.JobLauncher;

@ExtendWith(MockitoExtension.class)
class QuarantineManagementServiceTest {

    @Mock
    private QuarantineRecordRepository quarantineRecordRepository;
    @Mock
    private BatchRunRepository batchRunRepository;
    @Mock
    private JobLauncher asyncJobLauncher;
    @Mock
    private Job reprocessQuarantineJob;

    private QuarantineManagementService service;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new QuarantineManagementService(
                quarantineRecordRepository,
                batchRunRepository,
                new InvoiceDomainValidator(),
                objectMapper,
                asyncJobLauncher,
                reprocessQuarantineJob
        );
    }

    @Test
    void fixRecordValidatesSavesPayloadAndTransitionsToFixed() {
        QuarantineRecord record = new QuarantineRecord();
        record.setId(10L);
        record.setBatchId(UUID.randomUUID());
        record.setStatus(QuarantineStatus.PENDING);

        when(quarantineRecordRepository.findById(10L)).thenReturn(Optional.of(record));
        when(quarantineRecordRepository.save(any(QuarantineRecord.class))).thenAnswer(i -> i.getArgument(0));

        FixQuarantineRecordRequest req = new FixQuarantineRecordRequest(
                "30-50001091-2", "fa", 1, 10001L, "ars", new BigDecimal("121000.00"), LocalDate.of(2026, 11, 2)
        );

        QuarantineRecordResponse response = service.fixRecord(10L, req);

        assertThat(response.status()).isEqualTo("FIXED");
        assertThat(response.parsedPayload()).contains("30500010912");
    }

    @Test
    void fixRecordRejectsNonPendingStatus() {
        QuarantineRecord record = new QuarantineRecord();
        record.setId(11L);
        record.setStatus(QuarantineStatus.REPROCESSED);
        when(quarantineRecordRepository.findById(11L)).thenReturn(Optional.of(record));

        FixQuarantineRecordRequest req = new FixQuarantineRecordRequest(
                "30500010912", "FA", 1, 10001L, "ARS", new BigDecimal("121000.00"), LocalDate.of(2026, 11, 2)
        );

        assertThatThrownBy(() -> service.fixRecord(11L, req))
                .isInstanceOf(QuarantineStateConflictException.class);
    }

    @Test
    void reprocessBatchLaunchesJobWhenFixedRecordsExist() throws Exception {
        UUID batchId = UUID.randomUUID();
        BatchRun batchRun = new BatchRun();
        batchRun.setId(batchId);
        batchRun.setPeriodFrom(LocalDate.of(2026, 11, 1));
        batchRun.setPeriodTo(LocalDate.of(2026, 11, 30));

        when(batchRunRepository.findById(batchId)).thenReturn(Optional.of(batchRun));
        when(quarantineRecordRepository.existsByBatchIdAndStatus(batchId, QuarantineStatus.FIXED)).thenReturn(true);
        when(asyncJobLauncher.run(eq(reprocessQuarantineJob), any(JobParameters.class)))
                .thenReturn(new JobExecution(99L));

        BatchResponse response = service.reprocessBatch(batchId);

        assertThat(response.batchId()).isEqualTo(batchId);
        assertThat(response.status()).isEqualTo("REPROCESSING");
        verify(asyncJobLauncher).run(eq(reprocessQuarantineJob), any(JobParameters.class));
    }
}

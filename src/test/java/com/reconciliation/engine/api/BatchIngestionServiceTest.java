package com.reconciliation.engine.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.BatchStatus;
import com.reconciliation.engine.domain.FileStoragePort;
import com.reconciliation.engine.infrastructure.Sha256StreamingHasher;
import java.nio.charset.StandardCharsets;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class BatchIngestionServiceTest {

    @Mock
    private BatchRunRepository batchRunRepository;
    @Mock
    private FileStoragePort fileStoragePort;
    @Mock
    private JobLauncher asyncJobLauncher;
    @Mock
    private Job invoiceReconciliationJob;
    @Mock
    private TransactionTemplate transactionTemplate;

    private BatchIngestionService service;

    @BeforeEach
    void setUp() {
        service = new BatchIngestionService(
                batchRunRepository,
                fileStoragePort,
                new Sha256StreamingHasher(),
                asyncJobLauncher,
                invoiceReconciliationJob,
                transactionTemplate
        );
    }

    @Test
    void rejectsEmptyFileNonCsvAndInvalidDateRange() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "a.csv", "text/csv", new byte[0]);
        assertThatThrownBy(() -> service.ingest(emptyFile, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .isInstanceOf(InvalidBatchRequestException.class);

        MockMultipartFile txtFile = new MockMultipartFile(
                "file", "a.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.ingest(txtFile, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .isInstanceOf(InvalidBatchRequestException.class);

        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "a.csv", "text/csv", "hello".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.ingest(csvFile, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1)))
                .isInstanceOf(InvalidBatchRequestException.class);
    }

    @Test
    void storesFilePersistsQueuedBatchAndLaunchesJobAsync() throws Exception {
        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "invoices.csv", "text/csv", "cuit_emisor\n30500010912\n".getBytes(StandardCharsets.UTF_8));

        when(batchRunRepository.findFirstByFileHashSha256AndStatusIn(any(), any())).thenReturn(Optional.empty());
        when(batchRunRepository.findFirstByStatusInAndPeriodFromLessThanEqualAndPeriodToGreaterThanEqual(
                any(), any(), any())).thenReturn(Optional.empty());
        when(fileStoragePort.store(any(), eq("invoices.csv"), any())).thenReturn("/tmp/batches/file.csv");
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<BatchRun> callback = invocation.getArgument(0);
            return callback.doInTransaction(org.mockito.Mockito.mock(TransactionStatus.class));
        });
        when(batchRunRepository.save(any(BatchRun.class))).thenAnswer(inv -> inv.getArgument(0));
        when(asyncJobLauncher.run(eq(invoiceReconciliationJob), any(JobParameters.class)))
                .thenReturn(new JobExecution(1L));

        BatchResponse response = service.ingest(csvFile, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThat(response.batchId()).isNotNull();
        assertThat(response.status()).isEqualTo(BatchStatus.QUEUED.name());
        verify(asyncJobLauncher).run(eq(invoiceReconciliationJob), any(JobParameters.class));
    }
}

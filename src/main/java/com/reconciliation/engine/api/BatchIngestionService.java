package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.BatchStatus;
import com.reconciliation.engine.domain.FileStoragePort;
import com.reconciliation.engine.infrastructure.Sha256StreamingHasher;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BatchIngestionService {

    private static final Set<BatchStatus> ACTIVE_OR_COMPLETED_STATUSES = EnumSet.of(
            BatchStatus.QUEUED,
            BatchStatus.RUNNING,
            BatchStatus.COMPLETED,
            BatchStatus.COMPLETED_WITH_ERRORS
    );

    private static final Set<BatchStatus> IN_PROGRESS_STATUSES = EnumSet.of(
            BatchStatus.QUEUED,
            BatchStatus.RUNNING
    );

    private final BatchRunRepository batchRunRepository;
    private final FileStoragePort fileStoragePort;
    private final Sha256StreamingHasher sha256Hasher;
    private final JobLauncher asyncJobLauncher;
    private final Job invoiceReconciliationJob;
    private final TransactionTemplate transactionTemplate;

    public BatchIngestionService(
            BatchRunRepository batchRunRepository,
            FileStoragePort fileStoragePort,
            Sha256StreamingHasher sha256Hasher,
            @Qualifier("asyncJobLauncher") JobLauncher asyncJobLauncher,
            @Qualifier("invoiceReconciliationJob") Job invoiceReconciliationJob,
            TransactionTemplate transactionTemplate
    ) {
        this.batchRunRepository = batchRunRepository;
        this.fileStoragePort = fileStoragePort;
        this.sha256Hasher = sha256Hasher;
        this.asyncJobLauncher = asyncJobLauncher;
        this.invoiceReconciliationJob = invoiceReconciliationJob;
        this.transactionTemplate = transactionTemplate;
    }

    public BatchResponse ingest(MultipartFile file, LocalDate periodFrom, LocalDate periodTo) {
        validateRequest(file, periodFrom, periodTo);

        String fileHash = computeHash(file);

        batchRunRepository.findFirstByFileHashSha256AndStatusIn(fileHash, ACTIVE_OR_COMPLETED_STATUSES)
                .ifPresent(existing -> {
                    throw new DuplicateBatchException(existing.getId());
                });

        batchRunRepository.findFirstByStatusInAndPeriodFromLessThanEqualAndPeriodToGreaterThanEqual(
                        IN_PROGRESS_STATUSES, periodTo, periodFrom)
                .ifPresent(existing -> {
                    throw new OverlappingPeriodException(
                            existing.getId(), existing.getPeriodFrom(), existing.getPeriodTo());
                });

        UUID batchId = UUID.randomUUID();
        String originalFilename = file.getOriginalFilename();
        String storagePath = storeFile(batchId, originalFilename, file);

        BatchRun saved = transactionTemplate.execute(status -> {
            BatchRun batchRun = new BatchRun();
            batchRun.setId(batchId);
            batchRun.setFilename(originalFilename != null ? originalFilename : "invoices.csv");
            batchRun.setFileHashSha256(fileHash);
            batchRun.setStoragePath(storagePath);
            batchRun.setPeriodFrom(periodFrom);
            batchRun.setPeriodTo(periodTo);
            batchRun.setStatus(BatchStatus.QUEUED);
            return batchRunRepository.save(batchRun);
        });

        launchJobAsync(saved.getId(), storagePath, periodFrom, periodTo);

        return new BatchResponse(saved.getId(), saved.getStatus().name());
    }

    private void validateRequest(MultipartFile file, LocalDate periodFrom, LocalDate periodTo) {
        if (file == null || file.isEmpty()) {
            throw new InvalidBatchRequestException("Uploaded CSV file must not be empty");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.trim().toLowerCase().endsWith(".csv")) {
            throw new InvalidBatchRequestException("File must have a .csv extension");
        }
        if (periodFrom == null || periodTo == null) {
            throw new InvalidBatchRequestException("periodFrom and periodTo are required");
        }
        if (periodFrom.isAfter(periodTo)) {
            throw new InvalidBatchRequestException("periodFrom must be less than or equal to periodTo");
        }
    }

    private String computeHash(MultipartFile file) {
        try (InputStream is = file.getInputStream()) {
            return sha256Hasher.hash(is);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read uploaded file stream for hashing", ex);
        }
    }

    private String storeFile(UUID batchId, String originalFilename, MultipartFile file) {
        try (InputStream is = file.getInputStream()) {
            return fileStoragePort.store(batchId, originalFilename, is);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read uploaded file stream for storage", ex);
        }
    }

    private void launchJobAsync(UUID batchId, String storagePath, LocalDate periodFrom, LocalDate periodTo) {
        JobParameters params = new JobParametersBuilder()
                .addString("batchId", batchId.toString())
                .addString("filePath", storagePath)
                .addString("periodFrom", periodFrom.toString())
                .addString("periodTo", periodTo.toString())
                .toJobParameters();
        try {
            asyncJobLauncher.run(invoiceReconciliationJob, params);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to launch reconciliation job for batch " + batchId, ex);
        }
    }
}

package com.reconciliation.engine.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.InvoiceDomainValidator;
import com.reconciliation.engine.domain.NormalizedInvoiceData;
import com.reconciliation.engine.domain.QuarantineRecord;
import com.reconciliation.engine.domain.QuarantineRecordRepository;
import com.reconciliation.engine.domain.QuarantineStatus;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuarantineManagementService {

    private final QuarantineRecordRepository quarantineRecordRepository;
    private final BatchRunRepository batchRunRepository;
    private final InvoiceDomainValidator invoiceDomainValidator;
    private final ObjectMapper objectMapper;
    private final JobLauncher asyncJobLauncher;
    private final Job reprocessQuarantineJob;

    public QuarantineManagementService(
            QuarantineRecordRepository quarantineRecordRepository,
            BatchRunRepository batchRunRepository,
            InvoiceDomainValidator invoiceDomainValidator,
            ObjectMapper objectMapper,
            @Qualifier("asyncJobLauncher") JobLauncher asyncJobLauncher,
            @Qualifier("reprocessQuarantineJob") Job reprocessQuarantineJob
    ) {
        this.quarantineRecordRepository = quarantineRecordRepository;
        this.batchRunRepository = batchRunRepository;
        this.invoiceDomainValidator = invoiceDomainValidator;
        this.objectMapper = objectMapper;
        this.asyncJobLauncher = asyncJobLauncher;
        this.reprocessQuarantineJob = reprocessQuarantineJob;
    }

    @Transactional
    public QuarantineRecordResponse fixRecord(Long recordId, FixQuarantineRecordRequest request) {
        QuarantineRecord record = quarantineRecordRepository.findById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Quarantine record not found: " + recordId));

        if (record.getStatus() != QuarantineStatus.PENDING) {
            throw new QuarantineStateConflictException(
                    "Quarantine record " + recordId + " is in status " + record.getStatus()
                            + " and cannot be modified (expected PENDING)"
            );
        }

        NormalizedInvoiceData normalized = invoiceDomainValidator.validateAndNormalize(
                request.cuitEmisor(),
                request.tipoComprobante(),
                request.puntoVenta(),
                request.numeroComprobante(),
                request.moneda(),
                request.montoTotal(),
                request.fechaEmision()
        );

        try {
            record.setParsedPayload(objectMapper.writeValueAsString(normalized));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize corrected payload", ex);
        }

        record.setStatus(QuarantineStatus.FIXED);
        QuarantineRecord saved = quarantineRecordRepository.save(record);
        return QuarantineRecordResponse.from(saved);
    }

    public BatchResponse reprocessBatch(UUID batchId) {
        BatchRun batchRun = batchRunRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found: " + batchId));

        if (!quarantineRecordRepository.existsByBatchIdAndStatus(batchId, QuarantineStatus.FIXED)) {
            throw new QuarantineStateConflictException(
                    "No FIXED quarantine records found for batch " + batchId
            );
        }

        JobParameters params = new JobParametersBuilder()
                .addString("batchId", batchId.toString())
                .addString("periodFrom", batchRun.getPeriodFrom().toString())
                .addString("periodTo", batchRun.getPeriodTo().toString())
                .addLong("reprocessTimestamp", System.currentTimeMillis())
                .toJobParameters();

        try {
            asyncJobLauncher.run(reprocessQuarantineJob, params);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to launch reprocess job for batch " + batchId, ex);
        }

        return new BatchResponse(batchId, "REPROCESSING");
    }
}

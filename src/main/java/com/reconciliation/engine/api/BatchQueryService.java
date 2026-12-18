package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.BatchRun;
import com.reconciliation.engine.domain.BatchRunRepository;
import com.reconciliation.engine.domain.QuarantineRecordRepository;
import com.reconciliation.engine.domain.QuarantineStatus;
import com.reconciliation.engine.domain.ReconciliationResultRepository;
import com.reconciliation.engine.domain.ReconciliationStatus;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BatchQueryService {

    private final BatchRunRepository batchRunRepository;
    private final ReconciliationResultRepository reconciliationResultRepository;
    private final QuarantineRecordRepository quarantineRecordRepository;

    public BatchQueryService(
            BatchRunRepository batchRunRepository,
            ReconciliationResultRepository reconciliationResultRepository,
            QuarantineRecordRepository quarantineRecordRepository
    ) {
        this.batchRunRepository = batchRunRepository;
        this.reconciliationResultRepository = reconciliationResultRepository;
        this.quarantineRecordRepository = quarantineRecordRepository;
    }

    public Page<BatchDetailResponse> listBatches(Pageable pageable) {
        return batchRunRepository.findAll(pageable).map(BatchDetailResponse::from);
    }

    public BatchDetailResponse getBatch(UUID batchId) {
        BatchRun batchRun = batchRunRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found: " + batchId));
        return BatchDetailResponse.from(batchRun);
    }

    public Page<ReconciliationResultResponse> getReconciliations(
            UUID batchId,
            ReconciliationStatus status,
            String cuitEmisor,
            Pageable pageable
    ) {
        ensureBatchExists(batchId);
        return reconciliationResultRepository
                .findAll(ReconciliationSpecifications.forBatch(batchId, status, cuitEmisor), pageable)
                .map(ReconciliationResultResponse::from);
    }

    public Page<QuarantineRecordResponse> getQuarantineRecords(
            UUID batchId,
            QuarantineStatus status,
            Pageable pageable
    ) {
        ensureBatchExists(batchId);
        return quarantineRecordRepository
                .findAll(QuarantineSpecifications.forBatch(batchId, status), pageable)
                .map(QuarantineRecordResponse::from);
    }

    private void ensureBatchExists(UUID batchId) {
        if (!batchRunRepository.existsById(batchId)) {
            throw new ResourceNotFoundException("Batch not found: " + batchId);
        }
    }
}

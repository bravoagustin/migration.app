package com.reconciliation.engine.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface QuarantineRecordRepository
        extends JpaRepository<QuarantineRecord, Long>, JpaSpecificationExecutor<QuarantineRecord> {

    boolean existsByBatchIdAndStatus(UUID batchId, QuarantineStatus status);
}

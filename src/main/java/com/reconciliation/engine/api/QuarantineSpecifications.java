package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.QuarantineRecord;
import com.reconciliation.engine.domain.QuarantineStatus;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class QuarantineSpecifications {

    private QuarantineSpecifications() {
    }

    public static Specification<QuarantineRecord> forBatch(UUID batchId, QuarantineStatus status) {
        Specification<QuarantineRecord> spec = (root, query, cb) ->
                cb.equal(root.get("batchId"), batchId);

        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }

        return spec;
    }
}

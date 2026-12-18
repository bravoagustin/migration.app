package com.reconciliation.engine.api;

import com.reconciliation.engine.domain.CuitValidator;
import com.reconciliation.engine.domain.ReconciliationResult;
import com.reconciliation.engine.domain.ReconciliationStatus;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class ReconciliationSpecifications {

    private ReconciliationSpecifications() {
    }

    public static Specification<ReconciliationResult> forBatch(
            UUID batchId,
            ReconciliationStatus status,
            String cuitEmisor
    ) {
        Specification<ReconciliationResult> spec = (root, query, cb) ->
                cb.equal(root.get("batchId"), batchId);

        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }

        if (cuitEmisor != null && !cuitEmisor.isBlank()) {
            String normalizedCuit = CuitValidator.normalize(cuitEmisor);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("cuitEmisor"), normalizedCuit));
        }

        return spec;
    }
}

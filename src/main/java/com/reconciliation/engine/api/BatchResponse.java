package com.reconciliation.engine.api;

import java.util.UUID;

public record BatchResponse(UUID batchId, String status) {
}

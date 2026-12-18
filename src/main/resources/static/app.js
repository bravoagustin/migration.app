const state = {
    selectedBatchId: null,
    activeTab: "reconciliations",
    recPage: 0,
    quarPage: 0,
    pollTimer: null
};

const el = (id) => document.getElementById(id);

function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;");
}

function formatMoney(amount, currency) {
    if (amount === null || amount === undefined) return "—";
    const num = Number(amount).toLocaleString("es-AR", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
    return `${currency ? currency + " " : ""}${num}`;
}

function showAlert(target, message, type = "info", extraHtml = "") {
    target.className = `alert alert-${type}`;
    target.innerHTML = `<span>${escapeHtml(message)}</span>${extraHtml}`;
    target.classList.remove("hidden");
}

function hideAlert(target) {
    target.classList.add("hidden");
}

async function apiFetch(url, options = {}) {
    const response = await fetch(url, options);
    const text = await response.text();
    let data = null;
    try {
        data = text ? JSON.parse(text) : null;
    } catch {
        data = { detail: text };
    }
    if (!response.ok) {
        const err = new Error(data?.detail || data?.title || `HTTP ${response.status}`);
        err.status = response.status;
        err.problem = data;
        throw err;
    }
    return data;
}

async function loadBatches() {
    const page = await apiFetch("/api/v1/batches?page=0&size=20&sort=createdAt,desc");
    const batches = page.content || [];
    el("batchCountBadge").textContent = String(page.totalElements ?? batches.length);

    const listEl = el("batchList");
    if (batches.length === 0) {
        listEl.innerHTML = `<p class="muted">Sin lotes cargados todavía.</p>`;
        return;
    }

    listEl.innerHTML = batches.map((b) => `
        <button type="button" class="batch-item ${b.batchId === state.selectedBatchId ? "active" : ""}"
                data-batch-id="${escapeHtml(b.batchId)}">
            <div class="batch-item-top">
                <span>${escapeHtml(b.filename)}</span>
                <span class="badge status-${escapeHtml(b.status)}">${escapeHtml(b.status)}</span>
            </div>
            <div class="batch-item-meta">
                ${escapeHtml(b.periodFrom)} → ${escapeHtml(b.periodTo)} ·
                Match: ${b.matchedRecords} · Disc: ${b.discrepancyRecords} · Cuar: ${b.quarantineRecords}
            </div>
        </button>
    `).join("");

    listEl.querySelectorAll(".batch-item").forEach((btn) => {
        btn.addEventListener("click", () => selectBatch(btn.dataset.batchId));
    });

    if (!state.selectedBatchId && batches.length > 0) {
        selectBatch(batches[0].batchId);
    }
}

async function selectBatch(batchId) {
    state.selectedBatchId = batchId;
    state.recPage = 0;
    state.quarPage = 0;
    el("emptyState").classList.add("hidden");
    el("batchDetailsContainer").classList.remove("hidden");
    await refreshSelectedBatch();
    await loadBatches();
}

async function refreshSelectedBatch() {
    if (!state.selectedBatchId) return;
    const detail = await apiFetch(`/api/v1/batches/${state.selectedBatchId}`);

    el("detailFilename").textContent = detail.filename;
    el("detailBatchId").textContent = detail.batchId;
    el("detailPeriod").textContent = `${detail.periodFrom} → ${detail.periodTo}`;

    const badge = el("detailStatusBadge");
    badge.textContent = detail.status;
    badge.className = `badge status-${detail.status}`;

    el("kpiTotal").textContent = String(detail.totalRecords);
    el("kpiValid").textContent = String(detail.validRecords);
    el("kpiMatched").textContent = String(detail.matchedRecords);
    el("kpiDiscrepancy").textContent = String(detail.discrepancyRecords);
    el("kpiQuarantine").textContent = String(detail.quarantineRecords);
    el("quarantineTabBadge").textContent = String(detail.quarantineRecords);

    if (detail.status === "QUEUED" || detail.status === "RUNNING") {
        schedulePolling();
    } else {
        stopPolling();
    }

    await Promise.all([loadReconciliations(), loadQuarantine()]);
}

function schedulePolling() {
    if (state.pollTimer) return;
    state.pollTimer = setInterval(async () => {
        try {
            await refreshSelectedBatch();
            await loadBatches();
        } catch (err) {
            console.error(err);
        }
    }, 1500);
}

function stopPolling() {
    if (state.pollTimer) {
        clearInterval(state.pollTimer);
        state.pollTimer = null;
    }
}

async function loadReconciliations() {
    if (!state.selectedBatchId) return;
    const params = new URLSearchParams({
        page: String(state.recPage),
        size: "10"
    });
    const status = el("recStatusFilter").value;
    const cuit = el("recCuitFilter").value.trim();
    if (status) params.set("status", status);
    if (cuit) params.set("cuitEmisor", cuit);

    const page = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/reconciliations?${params}`);
    const rows = page.content || [];
    const tbody = el("reconciliationsBody");

    if (rows.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6" class="muted">Sin resultados para los filtros seleccionados.</td></tr>`;
    } else {
        tbody.innerHTML = rows.map((r) => `
            <tr>
                <td class="mono">${escapeHtml(r.cuitEmisor)}</td>
                <td>${escapeHtml(r.tipoComprobante)} ${String(r.puntoVenta).padStart(4, "0")}-${String(r.numeroComprobante).padStart(8, "0")}</td>
                <td><span class="badge status-${escapeHtml(r.status)}">${escapeHtml(r.status)}</span></td>
                <td>${escapeHtml(formatMoney(r.internalAmount, r.internalCurrency))}</td>
                <td>${escapeHtml(formatMoney(r.externalAmount, r.externalCurrency))}</td>
                <td>${r.amountDiff !== null && r.amountDiff !== undefined ? escapeHtml(formatMoney(r.amountDiff, "")) : "—"}</td>
            </tr>
        `).join("");
    }

    const totalPages = Math.max(page.totalPages || 1, 1);
    el("recPageInfo").textContent = `Página ${state.recPage + 1} de ${totalPages} (${page.totalElements} registros)`;
    el("recPrevBtn").disabled = state.recPage <= 0;
    el("recNextBtn").disabled = state.recPage + 1 >= totalPages;
}

async function loadQuarantine() {
    if (!state.selectedBatchId) return;
    const params = new URLSearchParams({
        page: String(state.quarPage),
        size: "10"
    });
    const status = el("quarStatusFilter").value;
    if (status) params.set("status", status);

    const page = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/quarantine?${params}`);
    const rows = page.content || [];
    const tbody = el("quarantineBody");

    // Check if any FIXED records exist across the batch to enable Reprocess button
    const fixedCheck = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/quarantine?status=FIXED&page=0&size=1`);
    el("reprocessBtn").disabled = (fixedCheck.totalElements || 0) === 0;

    if (rows.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5" class="muted">Sin registros en cuarentena.</td></tr>`;
    } else {
        tbody.innerHTML = rows.map((q) => `
            <tr>
                <td>${q.lineNumber ?? "—"}</td>
                <td><span class="badge status-${escapeHtml(q.status)}">${escapeHtml(q.status)}</span></td>
                <td>
                    <strong>${escapeHtml(q.errorCode)}</strong><br>
                    <span class="muted">${escapeHtml(q.errorMessage)}</span>
                </td>
                <td class="mono">${escapeHtml(q.parsedPayload || q.rawRecord)}</td>
                <td>
                    ${q.status === "PENDING"
                        ? `<button type="button" class="btn btn-secondary btn-sm fix-btn" data-record='${escapeHtml(JSON.stringify(q))}'>Corregir</button>`
                        : `<span class="muted">—</span>`}
                </td>
            </tr>
        `).join("");

        tbody.querySelectorAll(".fix-btn").forEach((btn) => {
            btn.addEventListener("click", () => openFixModal(JSON.parse(btn.dataset.record)));
        });
    }

    const totalPages = Math.max(page.totalPages || 1, 1);
    el("quarPageInfo").textContent = `Página ${state.quarPage + 1} de ${totalPages} (${page.totalElements} registros)`;
    el("quarPrevBtn").disabled = state.quarPage <= 0;
    el("quarNextBtn").disabled = state.quarPage + 1 >= totalPages;
}

function openFixModal(record) {
    el("fixRecordIdLabel").textContent = String(record.id);
    el("fixRawPreview").textContent = record.rawRecord || "";
    hideAlert(el("fixError"));

    const parts = (record.rawRecord || "").split(",");
    el("fixCuit").value = (parts[0] || "").trim();
    el("fixTipo").value = ["FA", "FB", "FC", "NCA", "NCB"].includes((parts[1] || "").trim().toUpperCase())
        ? parts[1].trim().toUpperCase()
        : "FA";
    el("fixPuntoVenta").value = Number(parts[2]) > 0 ? Number(parts[2]) : 1;
    el("fixNumero").value = Number(parts[3]) > 0 ? Number(parts[3]) : 1;
    el("fixMoneda").value = ["ARS", "USD"].includes((parts[4] || "").trim().toUpperCase())
        ? parts[4].trim().toUpperCase()
        : "ARS";
    el("fixMonto").value = Number(parts[5]) > 0 ? parts[5].trim() : "1.00";
    el("fixFecha").value = /^\d{4}-\d{2}-\d{2}$/.test((parts[6] || "").trim())
        ? parts[6].trim()
        : el("periodFrom").value;

    el("fixForm").dataset.recordId = String(record.id);
    el("fixModal").classList.remove("hidden");
}

function closeFixModal() {
    el("fixModal").classList.add("hidden");
}

el("csvFile").addEventListener("change", (e) => {
    const file = e.target.files[0];
    el("fileLabel").innerHTML = file
        ? `Archivo: <strong>${escapeHtml(file.name)}</strong>`
        : `Seleccionar archivo <strong>.csv</strong>`;
});

el("uploadForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const fileInput = el("csvFile");
    if (!fileInput.files[0]) return;

    const feedback = el("uploadFeedback");
    hideAlert(feedback);
    el("uploadBtn").disabled = true;

    const formData = new FormData();
    formData.append("file", fileInput.files[0]);
    formData.append("periodFrom", el("periodFrom").value);
    formData.append("periodTo", el("periodTo").value);

    try {
        const res = await apiFetch("/api/v1/batches", { method: "POST", body: formData });
        showAlert(feedback, `Lote aceptado (${res.status}): ${res.batchId}`, "info");
        fileInput.value = "";
        el("fileLabel").innerHTML = `Seleccionar archivo <strong>.csv</strong>`;
        await selectBatch(res.batchId);
    } catch (err) {
        const existingId = err.problem?.batchId || err.problem?.conflictingBatchId;
        const jumpBtn = existingId
            ? ` <button type="button" class="btn btn-secondary btn-sm" id="jumpExistingBtn">Ver lote</button>`
            : "";
        showAlert(feedback, err.message, "error", jumpBtn);
        if (existingId) {
            el("jumpExistingBtn")?.addEventListener("click", () => selectBatch(existingId));
        }
    } finally {
        el("uploadBtn").disabled = false;
    }
});

document.querySelectorAll(".tab").forEach((tabBtn) => {
    tabBtn.addEventListener("click", () => {
        document.querySelectorAll(".tab").forEach((t) => t.classList.remove("active"));
        tabBtn.classList.add("active");
        const target = tabBtn.dataset.tab;
        state.activeTab = target;
        el("tab-reconciliations").classList.toggle("hidden", target !== "reconciliations");
        el("tab-quarantine").classList.toggle("hidden", target !== "quarantine");
    });
});

el("recFilterBtn").addEventListener("click", () => { state.recPage = 0; loadReconciliations(); });
el("recPrevBtn").addEventListener("click", () => { state.recPage--; loadReconciliations(); });
el("recNextBtn").addEventListener("click", () => { state.recPage++; loadReconciliations(); });

el("quarFilterBtn").addEventListener("click", () => { state.quarPage = 0; loadQuarantine(); });
el("quarPrevBtn").addEventListener("click", () => { state.quarPage--; loadQuarantine(); });
el("quarNextBtn").addEventListener("click", () => { state.quarPage++; loadQuarantine(); });

el("closeFixModal").addEventListener("click", closeFixModal);

el("fixForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const recordId = el("fixForm").dataset.recordId;
    hideAlert(el("fixError"));

    const payload = {
        cuitEmisor: el("fixCuit").value.trim(),
        tipoComprobante: el("fixTipo").value,
        puntoVenta: Number(el("fixPuntoVenta").value),
        numeroComprobante: Number(el("fixNumero").value),
        moneda: el("fixMoneda").value,
        montoTotal: Number(el("fixMonto").value),
        fechaEmision: el("fixFecha").value
    };

    try {
        await apiFetch(`/api/v1/quarantine/${recordId}`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        closeFixModal();
        showAlert(el("quarantineFeedback"), `Registro #${recordId} guardado como FIXED.`, "info");
        await refreshSelectedBatch();
    } catch (err) {
        showAlert(el("fixError"), err.message, "error");
    }
});

el("reprocessBtn").addEventListener("click", async () => {
    if (!state.selectedBatchId) return;
    const feedback = el("quarantineFeedback");
    hideAlert(feedback);
    try {
        const res = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/quarantine/reprocess`, {
            method: "POST"
        });
        showAlert(feedback, `Reprocesamiento lanzado (${res.status}). Actualizando métricas...`, "info");
        setTimeout(async () => {
            await refreshSelectedBatch();
            await loadBatches();
        }, 1200);
    } catch (err) {
        showAlert(feedback, err.message, "error");
    }
});

el("refreshAllBtn").addEventListener("click", async () => {
    await loadBatches();
    if (state.selectedBatchId) {
        await refreshSelectedBatch();
    }
});

loadBatches().catch((err) => console.error("Failed to load initial batches:", err));

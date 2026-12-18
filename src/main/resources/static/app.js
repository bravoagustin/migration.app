const DEMO_CSV_CONTENT = [
    "cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision",
    "30-50001091-2,FA,1,10001,ARS,121000.00,2026-11-02",
    "30-50001091-2,FA,1,10002,ARS,60500.50,2026-11-05",
    "30-50001091-2,NCA,1,101,ARS,12100.00,2026-11-08",
    "30-70948321-4,FA,2,20001,ARS,250000.00,2026-11-03",
    "20-20123456-6,FC,3,30001,USD,35000.00,2026-11-04",
    "33-69345023-9,FA,9,99999,ARS,50000.00,2026-11-05",
    "30-50001091-9,FA,1,88888,ARS,1000.00,2026-11-06"
].join("\n") + "\n";

const state = {
    selectedBatchId: null,
    activeTab: "reconciliations",
    recStatus: "",
    quarStatus: "",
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

function toast(message, type = "info") {
    const container = el("toastContainer");
    const node = document.createElement("div");
    node.className = `toast toast-${type}`;
    node.textContent = message;
    container.appendChild(node);
    setTimeout(() => node.remove(), 4000);
}

function showAlert(target, message, type = "info", extraHtml = "") {
    target.className = `alert alert-${type}`;
    target.innerHTML = `<span>${escapeHtml(message)}</span>${extraHtml}`;
    target.classList.remove("hidden");
}

function hideAlert(target) {
    target.classList.add("hidden");
}

function computeValidCuit(rawCuit) {
    const digits = (rawCuit || "").replace(/\D/g, "");
    if (digits.length >= 10) {
        const base = digits.slice(0, 10);
        const weights = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
        let sum = 0;
        for (let i = 0; i < 10; i++) {
            sum += Number(base[i]) * weights[i];
        }
        let check = 11 - (sum % 11);
        if (check === 11) check = 0;
        else if (check === 10) check = 9;
        return base + String(check);
    }
    return "30500010912";
}

function updateStepper(detail, hasFixed) {
    const steps = [el("step-1"), el("step-2"), el("step-3"), el("step-4")];
    steps.forEach((s) => s.classList.remove("active", "done"));

    if (!detail) {
        el("step-1").classList.add("active");
        return;
    }

    el("step-1").classList.add("done");
    if (detail.status === "QUEUED" || detail.status === "RUNNING") {
        el("step-2").classList.add("active");
        return;
    }

    el("step-2").classList.add("done");
    if (detail.quarantineRecords > 0 || hasFixed) {
        el("step-3").classList.add("done");
        el("step-4").classList.add("active");
    } else if (detail.status === "COMPLETED") {
        el("step-3").classList.add("done");
        el("step-4").classList.add("done");
    } else {
        el("step-3").classList.add("active");
    }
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

async function uploadCsvFile(file, periodFrom, periodTo, feedbackTarget) {
    hideAlert(feedbackTarget);
    const formData = new FormData();
    formData.append("file", file);
    formData.append("periodFrom", periodFrom);
    formData.append("periodTo", periodTo);

    try {
        const res = await apiFetch("/api/v1/batches", { method: "POST", body: formData });
        toast(`Lote aceptado (${res.status}): ${file.name}`, "success");
        showAlert(feedbackTarget, `Lote en cola: ${res.batchId}`, "info");
        await selectBatch(res.batchId);
    } catch (err) {
        const existingId = err.problem?.batchId || err.problem?.conflictingBatchId;
        const jumpBtn = existingId
            ? `<button type="button" class="btn btn-secondary btn-sm jump-existing-btn">Ir al lote existente →</button>`
            : "";
        showAlert(feedbackTarget, `${err.status || ""} ${err.message}`.trim(), "error", jumpBtn);
        toast(err.message, "error");
        if (existingId) {
            feedbackTarget.querySelector(".jump-existing-btn")
                ?.addEventListener("click", () => selectBatch(existingId));
        }
    }
}

function buildUniqueDemoCsv() {
    const uniqueNum = Math.floor(70000 + (Date.now() % 29000));
    return [
        "cuit_emisor,tipo_comprobante,punto_venta,numero_comprobante,moneda,monto_total,fecha_emision",
        "30-50001091-2,FA,1,10001,ARS,121000.00,2026-11-02",
        "30-50001091-2,FA,1,10002,ARS,60500.50,2026-11-05",
        "30-70948321-4,FA,2,20001,ARS,250000.00,2026-11-03",
        "20-20123456-6,FC,3,30001,USD,35000.00,2026-11-04",
        `33-69345023-9,FA,9,${uniqueNum},ARS,48500.00,2026-11-05`,
        `30-50001091-9,FA,1,${uniqueNum + 1},ARS,1250.00,2026-11-06`
    ].join("\n") + "\n";
}

function switchTab(tabName) {
    state.activeTab = tabName;
    document.querySelectorAll(".tab").forEach((t) => {
        t.classList.toggle("active", t.dataset.tab === tabName);
    });
    el("tab-reconciliations").classList.toggle("hidden", tabName !== "reconciliations");
    el("tab-quarantine").classList.toggle("hidden", tabName !== "quarantine");
}

async function loadBatches() {
    const page = await apiFetch("/api/v1/batches?page=0&size=20&sort=createdAt,desc");
    const batches = page.content || [];
    el("batchCountBadge").textContent = String(page.totalElements ?? batches.length);

    const listEl = el("batchList");
    if (batches.length === 0) {
        listEl.innerHTML = `<p class="muted">Sin lotes cargados todavía.</p>`;
        updateStepper(null, false);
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
                ✓ ${b.matchedRecords} · ≠ ${b.discrepancyRecords} · ⚠ ${b.quarantineRecords}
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

    const qBadge = el("quarantineTabBadge");
    qBadge.textContent = String(detail.quarantineRecords);
    qBadge.classList.toggle("hidden", detail.quarantineRecords === 0);

    if (detail.status === "QUEUED" || detail.status === "RUNNING") {
        schedulePolling();
    } else {
        stopPolling();
    }

    const fixedCheck = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/quarantine?status=FIXED&page=0&size=1`);
    const fixedCount = fixedCheck.totalElements || 0;
    el("reprocessBtn").disabled = fixedCount === 0;

    const callout = el("quarantineCallout");
    if (fixedCount > 0) {
        callout.classList.remove("hidden");
        el("calloutTitle").textContent = `Tienes ${fixedCount} registro(s) corregido(s) (FIXED) listos para reprocesar`;
        el("calloutDesc").textContent = "Presiona 'Reprocesar Registros FIXED' en Cuarentena para insertarlos y actualizar la conciliación.";
    } else if (detail.quarantineRecords > 0) {
        callout.classList.remove("hidden");
        el("calloutTitle").textContent = `Hay ${detail.quarantineRecords} registro(s) en cuarentena esperando corrección`;
        el("calloutDesc").textContent = "Ve a Cuarentena, haz clic en 'Corregir' (puedes usar 'Sugerir Corrección Válida') y luego presiona 'Reprocesar'.";
    } else {
        callout.classList.add("hidden");
    }

    updateStepper(detail, fixedCount > 0);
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
    }, 1200);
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
    const cuit = el("recCuitFilter").value.trim();
    if (state.recStatus) params.set("status", state.recStatus);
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
    if (state.quarStatus) params.set("status", state.quarStatus);

    const page = await apiFetch(`/api/v1/batches/${state.selectedBatchId}/quarantine?${params}`);
    const rows = page.content || [];
    const tbody = el("quarantineBody");

    if (rows.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5" class="muted">Sin registros en cuarentena para este filtro.</td></tr>`;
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
                        ? `<button type="button" class="btn btn-warning btn-sm fix-btn" data-record='${escapeHtml(JSON.stringify(q))}'>Corregir</button>`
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
    el("fixErrorCodeBadge").textContent = record.errorCode;
    el("fixErrorMessageText").textContent = record.errorMessage;
    el("fixRawPreview").textContent = `Línea cruda: ${record.rawRecord || ""}`;
    hideAlert(el("fixError"));

    const parts = (record.rawRecord || "").split(",");
    el("fixCuit").value = (parts[0] || "").trim();
    el("fixTipo").value = ["FA", "FB", "FC", "NCA", "NCB"].includes((parts[1] || "").trim().toUpperCase())
        ? parts[1].trim().toUpperCase()
        : "FA";
    el("fixPuntoVenta").value = Number(parts[2]) > 0 ? Number(parts[2]) : 1;
    el("fixNumero").value = Number(parts[3]) > 0 ? Number(parts[3]) : 88888;
    el("fixMoneda").value = ["ARS", "USD"].includes((parts[4] || "").trim().toUpperCase())
        ? parts[4].trim().toUpperCase()
        : "ARS";
    el("fixMonto").value = Number(parts[5]) > 0 ? parts[5].trim() : "1000.00";
    el("fixFecha").value = /^\d{4}-\d{2}-\d{2}$/.test((parts[6] || "").trim())
        ? parts[6].trim()
        : el("periodFrom").value;

    el("fixForm").dataset.recordId = String(record.id);
    el("fixModal").classList.remove("hidden");
}

function closeFixModal() {
    el("fixModal").classList.add("hidden");
}

el("autoFixBtn").addEventListener("click", () => {
    el("fixCuit").value = computeValidCuit(el("fixCuit").value);
    if (!["FA", "FB", "FC", "NCA", "NCB"].includes(el("fixTipo").value)) el("fixTipo").value = "FA";
    if (!(Number(el("fixPuntoVenta").value) > 0)) el("fixPuntoVenta").value = 1;
    if (!(Number(el("fixNumero").value) > 0)) el("fixNumero").value = 88888;
    if (!["ARS", "USD"].includes(el("fixMoneda").value)) el("fixMoneda").value = "ARS";
    if (!(Number(el("fixMonto").value) > 0)) el("fixMonto").value = "1000.00";
    if (!el("fixFecha").value) el("fixFecha").value = "2026-11-06";
    toast("Se completaron los valores válidos (CUIT módulo 11).", "info");
});

// Quick Demo Buttons
async function triggerStaticDemo() {
    const file = new File([DEMO_CSV_CONTENT], "sample_invoices.csv", { type: "text/csv" });
    await uploadCsvFile(file, "2026-11-01", "2026-11-30", el("demoFeedback"));
}

el("runDemoBtn").addEventListener("click", triggerStaticDemo);
el("emptyDemoBtn").addEventListener("click", triggerStaticDemo);
el("testDuplicateBtn").addEventListener("click", triggerStaticDemo);

el("runFreshDemoBtn").addEventListener("click", async () => {
    const file = new File([buildUniqueDemoCsv()], `demo_${Date.now()}.csv`, { type: "text/csv" });
    await uploadCsvFile(file, "2026-11-01", "2026-11-30", el("demoFeedback"));
});

// File upload & Drag-and-Drop
el("csvFile").addEventListener("change", (e) => {
    const file = e.target.files[0];
    el("fileLabel").innerHTML = file
        ? `Archivo: <strong>${escapeHtml(file.name)}</strong>`
        : `Arrastra un <strong>.csv</strong> o haz clic para elegir`;
});

const dropzone = el("dropzone");
dropzone.addEventListener("dragover", (e) => {
    e.preventDefault();
    dropzone.classList.add("dragover");
});
dropzone.addEventListener("dragleave", () => dropzone.classList.remove("dragover"));
dropzone.addEventListener("drop", (e) => {
    e.preventDefault();
    dropzone.classList.remove("dragover");
    if (e.dataTransfer.files.length > 0) {
        el("csvFile").files = e.dataTransfer.files;
        el("fileLabel").innerHTML = `Archivo: <strong>${escapeHtml(e.dataTransfer.files[0].name)}</strong>`;
    }
});

el("uploadForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const file = el("csvFile").files[0];
    if (!file) return;
    el("uploadBtn").disabled = true;
    await uploadCsvFile(file, el("periodFrom").value, el("periodTo").value, el("uploadFeedback"));
    el("csvFile").value = "";
    el("fileLabel").innerHTML = `Arrastra un <strong>.csv</strong> o haz clic para elegir`;
    el("uploadBtn").disabled = false;
});

// Tabs & Callout
document.querySelectorAll(".tab").forEach((tabBtn) => {
    tabBtn.addEventListener("click", () => switchTab(tabBtn.dataset.tab));
});

el("goToQuarantineBtn").addEventListener("click", () => switchTab("quarantine"));

// Filter chips
el("recChips").querySelectorAll(".chip").forEach((chip) => {
    chip.addEventListener("click", () => {
        el("recChips").querySelectorAll(".chip").forEach((c) => c.classList.remove("active"));
        chip.classList.add("active");
        state.recStatus = chip.dataset.status;
        state.recPage = 0;
        loadReconciliations();
    });
});

el("quarChips").querySelectorAll(".chip").forEach((chip) => {
    chip.addEventListener("click", () => {
        el("quarChips").querySelectorAll(".chip").forEach((c) => c.classList.remove("active"));
        chip.classList.add("active");
        state.quarStatus = chip.dataset.status;
        state.quarPage = 0;
        loadQuarantine();
    });
});

el("recFilterBtn").addEventListener("click", () => { state.recPage = 0; loadReconciliations(); });
el("recClearBtn").addEventListener("click", () => {
    el("recCuitFilter").value = "";
    state.recStatus = "";
    state.recPage = 0;
    el("recChips").querySelectorAll(".chip").forEach((c) => c.classList.toggle("active", c.dataset.status === ""));
    loadReconciliations();
});
el("recPrevBtn").addEventListener("click", () => { state.recPage--; loadReconciliations(); });
el("recNextBtn").addEventListener("click", () => { state.recPage++; loadReconciliations(); });

el("quarPrevBtn").addEventListener("click", () => { state.quarPage--; loadQuarantine(); });
el("quarNextBtn").addEventListener("click", () => { state.quarPage++; loadQuarantine(); });

el("closeFixModal").addEventListener("click", closeFixModal);
el("cancelFixModal").addEventListener("click", closeFixModal);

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
        toast(`Registro #${recordId} guardado como FIXED. Ahora presiona 'Reprocesar'.`, "success");
        showAlert(el("quarantineFeedback"), `Registro #${recordId} en estado FIXED. Presiona 'Reprocesar Registros FIXED'.`, "info");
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
        toast("Reprocesamiento iniciado. Actualizando conciliación...", "info");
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
    toast("Datos actualizados.", "info");
});

loadBatches().catch((err) => console.error("Failed to load initial batches:", err));

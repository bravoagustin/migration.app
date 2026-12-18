# ADR 002: Conciliación Set-Based en SQL (`FULL OUTER JOIN`)

## Contexto
El Step 2 (`reconcileInvoicesStep`) debe cruzar las facturas externas ingeridas de un lote (`ingested_invoices`) contra las facturas internas del período (`internal_invoices`) y clasificar cada par en uno de 5 estados (`MATCHED`, `AMOUNT_MISMATCH`, `CURRENCY_MISMATCH`, `MISSING_IN_INTERNAL`, `MISSING_IN_EXTERNAL`).

## Decisión
Se implementó un `Tasklet` (`ReconcileInvoicesTasklet`) que ejecuta un único `DELETE` + `INSERT INTO reconciliation_results ... SELECT ... FULL OUTER JOIN` en PostgreSQL mediante `NamedParameterJdbcTemplate`.

## Justificación y Consecuencias
- **Cero N+1:** Evita cargar miles de entidades en memoria o ejecutar consultas por cada factura desde Java.
- **Exactitud del período:** Al filtrar `internal_invoices` por `fecha_emision BETWEEN :periodFrom AND :periodTo` en un CTE previo al `FULL OUTER JOIN`, las facturas internas fuera de la ventana del lote nunca aparecen falsamente como `MISSING_IN_EXTERNAL`.
- **Reprocesamiento limpio:** Eliminar los resultados previos del `batch_id` dentro de la misma transacción del step antes de re-insertar garantiza cero duplicados en `reconciliation_results` tras corregir registros de cuarentena.
- **Trade-off:** La lógica de clasificación reside en SQL específico de PostgreSQL (`CTE` + `FULL OUTER JOIN`), lo que acopla el proyecto a PostgreSQL (coherente con el stack definido en `AGENTS.md`).

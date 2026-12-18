INSERT INTO internal_invoices (
    cuit_emisor, razon_social_emisor, tipo_comprobante, punto_venta, numero_comprobante,
    fecha_emision, moneda, monto_total, estado
) VALUES
    ('30500010912', 'Proveedor Alfa S.A.',       'FA',  1, 10001, '2026-11-02', 'ARS', 121000.00, 'ACTIVE'),
    ('30500010912', 'Proveedor Alfa S.A.',       'FA',  1, 10002, '2026-11-05', 'ARS',  60500.50, 'ACTIVE'),
    ('30500010912', 'Proveedor Alfa S.A.',       'NCA', 1,   101, '2026-11-08', 'ARS',  12100.00, 'ACTIVE'),
    ('30709483214', 'Logística Sur S.R.L.',      'FA',  2, 20001, '2026-11-03', 'ARS', 242000.00, 'ACTIVE'),
    ('30709483214', 'Logística Sur S.R.L.',      'FA',  2, 20002, '2026-11-10', 'USD',   1500.00, 'ACTIVE'),
    ('30709483214', 'Logística Sur S.R.L.',      'FB',  2, 20003, '2026-11-12', 'ARS',  48400.00, 'ACTIVE'),
    ('20201234566', 'Juan Pérez Consultores',    'FC',  3, 30001, '2026-11-04', 'ARS',  35000.00, 'ACTIVE'),
    ('20201234566', 'Juan Pérez Consultores',    'FC',  3, 30002, '2026-11-14', 'ARS',  72500.00, 'ACTIVE'),
    ('20201234566', 'Juan Pérez Consultores',    'FC',  3, 30003, '2026-11-20', 'USD',    850.00, 'ACTIVE'),
    ('27314567892', 'María Gómez Servicios',     'FA',  1, 40001, '2026-11-07', 'ARS', 181500.00, 'ACTIVE'),
    ('27314567892', 'María Gómez Servicios',     'FA',  1, 40002, '2026-11-16', 'ARS',  96800.00, 'ACTIVE'),
    ('27314567892', 'María Gómez Servicios',     'NCB', 1,   401, '2026-11-18', 'ARS',  15000.00, 'ACTIVE'),
    ('33693450239', 'Tecnología Andina S.A.',    'FA',  4, 50001, '2026-11-11', 'USD',   4200.00, 'ACTIVE'),
    ('33693450239', 'Tecnología Andina S.A.',    'FA',  4, 50002, '2026-11-22', 'ARS', 363000.00, 'ACTIVE'),
    ('33693450239', 'Tecnología Andina S.A.',    'FA',  4, 50003, '2026-11-25', 'ARS', 145200.00, 'ACTIVE'),
    ('33693450239', 'Tecnología Andina S.A.',    'FA',  4, 50004, '2026-11-28', 'USD',   2150.75, 'ACTIVE');

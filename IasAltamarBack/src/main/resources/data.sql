INSERT INTO accounts (number, client_id, type, alias, status, balance) VALUES
    ('4570018821', 'C-1001', 'SAVINGS',          'Nómina',            'ACTIVE',  7250000),
    ('4570026134', 'C-1001', 'CHECKING',         'Gastos',            'ACTIVE',  1180000),
    ('4570033307', 'C-2002', 'SAVINGS',          'Principal',         'ACTIVE',  640000),
    ('4570041952', 'C-3003', 'SAVINGS',          'Ahorro',            'BLOCKED', 2000000),
    ('4570057486', 'C-3003', 'SAVINGS',          'Viajes',            'ACTIVE',  15400),
    ('8800004417', 'E-9001', 'BUSINESS_PAYROLL', 'Nómina planta',     'ACTIVE',  912000000),
    ('8800009263', 'E-9002', 'BUSINESS_PAYROLL', 'Nómina sede norte', 'ACTIVE',  455300000)
ON CONFLICT (number) DO NOTHING;

INSERT INTO transfers (id, client_id, source_account, destination_account, amount, status, rejection_reason, created_at) VALUES
    (1, 'C-1001', '4570018821', '4570033307', 2500000, 'APPLIED',  NULL,                              '2026-12-01T14:20:00Z'),
    (2, 'C-1001', '4570026134', '4570057486', 1800000, 'APPLIED',  NULL,                              '2026-12-01T22:45:00Z'),
    (3, 'C-1001', '4570018821', '4570026134',  800000, 'APPLIED',  NULL,                              '2026-12-02T01:30:00Z'),
    (4, 'C-1001', '4570018821', '4570041952',  300000, 'REJECTED', 'DESTINATION_ACCOUNT_UNAVAILABLE', '2026-12-02T02:10:00Z'),
    (5, 'C-2002', '4570033307', '4570018821',  120000, 'APPLIED',  NULL,                              '2026-12-02T13:05:00Z'),
    (6, 'C-1001', '4570026134', '4570033307',  400000, 'APPLIED',  NULL,                              '2026-12-02T05:10:00Z')
ON CONFLICT (id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('transfers', 'id'), GREATEST((SELECT MAX(id) FROM transfers), 6));

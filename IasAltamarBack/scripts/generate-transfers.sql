DELETE FROM transfers WHERE description = 'Synthetic load';

INSERT INTO transfers (client_id, source_account, destination_account, amount, description, status, created_at)
SELECT 'E-9001',
       '8800004417',
       (ARRAY['4570018821', '4570026134', '4570033307', '4570057486', '8800009263'])[(1 + n % 5)::int],
       1000 + (n * 7919) % 2999001,
       'Synthetic load',
       'APPLIED',
       date_trunc('day', now()) - INTERVAL '395 days' + n * INTERVAL '85 seconds'
FROM generate_series(1::bigint, 400000) AS n;

ANALYZE transfers;

SELECT count(*) AS transfers, min(created_at) AS oldest, max(created_at) AS newest
FROM transfers
WHERE source_account = '8800004417';

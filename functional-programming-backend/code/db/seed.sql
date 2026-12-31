truncate payouts, sellers;

insert into sellers (id, name, status, tier, available_cents) values
  ('S-1001', 'Ines Moreau Ceramics',  'ACTIVE',    'STARTER',     124000),
  ('S-1002', 'Tomas Okafor Prints',   'ACTIVE',    'ESTABLISHED', 850000),
  ('S-1003', 'Juniper Leatherworks',  'SUSPENDED', 'STARTER',      30000),
  ('S-1004', 'Small Hours Candles',   'ACTIVE',    'STARTER',       6000);

insert into payouts (id, seller_id, status, amount_cents, fee_cents, memo,
                     requested_at, approved_at, closed_at, bank_reference) values
  ('00000000-0000-4000-8000-000000000001', 'S-1001', 'PAID', 190000, 1900, 'Studio rent',
   '2026-12-03T09:00:00Z', '2026-12-03T09:00:00Z', '2026-12-03T09:00:01Z', 'BNK-900001'),
  ('00000000-0000-4000-8000-000000000002', 'S-1001', 'PAID', 190000, 1900, 'Glaze order',
   '2026-12-08T09:00:00Z', '2026-12-08T09:00:00Z', '2026-12-08T09:00:01Z', 'BNK-900002'),
  ('00000000-0000-4000-8000-000000000003', 'S-1001', 'PAID',  90000,  900, 'Market stall',
   '2026-12-12T09:00:00Z', '2026-12-12T09:00:00Z', '2026-12-12T09:00:01Z', 'BNK-900003');

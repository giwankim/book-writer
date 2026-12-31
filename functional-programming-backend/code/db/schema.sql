drop table if exists payouts;
drop table if exists sellers;

create table sellers (
  id              text primary key,
  name            text   not null,
  status          text   not null check (status in ('ACTIVE','SUSPENDED')),
  tier            text   not null check (tier in ('STARTER','ESTABLISHED')),
  available_cents bigint not null check (available_cents >= 0)
);

create table payouts (
  id             uuid primary key,
  seller_id      text        not null references sellers(id),
  status         text        not null
    check (status in ('IN_REVIEW','APPROVED','REJECTED','PAID','FAILED')),
  amount_cents   bigint      not null check (amount_cents > 0),
  fee_cents      bigint      not null check (fee_cents >= 0),
  memo           text        not null,
  requested_at   timestamptz not null,
  approved_at    timestamptz,
  closed_at      timestamptz,
  bank_reference text,
  reason         text
);

create index payouts_seller_month on payouts (seller_id, requested_at);

create table outbox (
    id uuid primary key,
    seq bigint generated always as identity not null,
    topic varchar(100) not null,
    message_key varchar(100) not null,
    payload text not null,
    created_at timestamptz not null default now(),
    sent_at timestamptz
);

create index ix_outbox_pending on outbox (seq) where sent_at is null;
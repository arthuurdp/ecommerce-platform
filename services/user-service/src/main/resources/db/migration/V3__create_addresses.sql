create table addresses (
    id uuid primary key,
    user_id uuid references profiles (user_id) not null,
    recipient varchar(120) not null,
    line1 varchar(200) not null,
    line2 varchar(200),
    city varchar(100) not null,
    region varchar(100),
    postal_code varchar(20) not null,
    country varchar(2) not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index ix_addresses_user_id on addresses (user_id);
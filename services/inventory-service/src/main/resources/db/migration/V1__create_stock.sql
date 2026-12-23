create table stock (
    product_id uuid primary key,
    available integer not null check(available >= 0),
    reserved integer not null default 0 check(reserved >= 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
)
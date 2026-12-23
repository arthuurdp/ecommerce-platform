create table reservations (
    id uuid primary key,
    order_id uuid not null,
    product_id uuid references stock (product_id) not null,
    quantity integer check(quantity > 0) not null,
    status varchar(16) check(status in ('RESERVED', 'RELEASED', 'COMMITTED')) not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (order_id, product_id)
)
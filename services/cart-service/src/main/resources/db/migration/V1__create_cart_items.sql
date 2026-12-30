create table cart_items (
    id uuid primary key,
    user_id uuid not null,
    product_id uuid not null,
    quantity integer not null check(quantity between 1 and 99),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (user_id, product_id)
);


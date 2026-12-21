create table products (
    id uuid primary key not null,
    category_id uuid references categories(id) not null,
    name varchar(200) not null,
    description varchar(2000) not null,
    price_cents bigint check (price_cents > 0) not null,
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index ix_products_category_id on products (category_id);
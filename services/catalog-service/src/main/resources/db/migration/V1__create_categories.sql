create table categories (
    id uuid primary key,
    name varchar(80) not null,
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create unique index uq_categories_name on categories (lower(name));
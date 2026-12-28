create table profiles (
    user_id uuid primary key,
    full_name varchar(120),
    phone varchar(16),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
)
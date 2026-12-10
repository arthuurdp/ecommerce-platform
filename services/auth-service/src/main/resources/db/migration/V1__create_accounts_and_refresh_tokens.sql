create table accounts (
    id            uuid primary key,
    email         varchar(320) not null unique,
    password_hash varchar(100) not null,
    role          varchar(20)  not null,
    created_at    timestamptz  not null
);

create table refresh_tokens (
    id          uuid primary key,
    account_id  uuid        not null references accounts (id),
    family_id   uuid        not null,
    token_hash  char(64)    not null unique,
    expires_at  timestamptz not null,
    revoked_at  timestamptz,
    replaced_by uuid,
    created_at  timestamptz not null
);

create index idx_refresh_tokens_family_id on refresh_tokens (family_id);

-- Jalankan sekali di Neon SQL Editor SEBELUM push
alter table profiles add column if not exists title text not null default '';
create table if not exists clubs (
  id bigserial primary key,
  name text not null,
  about text not null default '',
  owner text not null references profiles(id) on delete cascade,
  created_at timestamptz not null default now()
);
create unique index if not exists clubs_name on clubs (lower(name));
create table if not exists members (
  club_id bigint not null references clubs(id) on delete cascade,
  user_id text not null references profiles(id) on delete cascade,
  primary key (club_id, user_id)
);
alter table messages add column if not exists club_id bigint references clubs(id) on delete cascade;

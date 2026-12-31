-- Jalankan di Neon SQL Editor SEBELUM push
create table if not exists tokens (
  token text primary key,
  user_id text not null references profiles(id) on delete cascade,
  at timestamptz not null default now()
);

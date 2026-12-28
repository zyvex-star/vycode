-- Jalankan sekali di Neon: SQL Editor
create table if not exists profiles (
  id text primary key,
  name text not null,
  verified boolean not null default false,
  banned boolean not null default false,
  created_at timestamptz not null default now()
);
create table if not exists messages (
  id bigserial primary key,
  user_id text not null references profiles(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now()
);
create table if not exists reports (
  message_id bigint not null references messages(id) on delete cascade,
  user_id text not null references profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (message_id, user_id)
);
create table if not exists announcements (
  id bigserial primary key,
  title text not null,
  body text not null,
  created_at timestamptz not null default now()
);
create table if not exists admin_fails (
  ip text not null,
  at timestamptz not null default now()
);
create index if not exists messages_user on messages(user_id, created_at desc);

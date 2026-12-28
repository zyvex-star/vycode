-- Jalankan sekali di Neon SQL Editor (setelah neon.sql)
alter table profiles add column if not exists bio text not null default '';
alter table profiles add column if not exists badges text[] not null default '{}';
alter table profiles add column if not exists warnings int not null default 0;
alter table profiles add column if not exists muted_until timestamptz;
create table if not exists follows (
  follower text not null references profiles(id) on delete cascade,
  target text not null references profiles(id) on delete cascade,
  primary key (follower, target)
);
create table if not exists tickets (
  id bigserial primary key,
  user_id text not null references profiles(id) on delete cascade,
  target_id text references profiles(id) on delete set null,
  body text not null,
  done boolean not null default false,
  created_at timestamptz not null default now()
);
create table if not exists notices (
  id bigserial primary key,
  user_id text not null references profiles(id) on delete cascade,
  body text not null,
  seen boolean not null default false,
  created_at timestamptz not null default now()
);

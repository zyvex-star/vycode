-- Jalankan di Neon SQL Editor setelah neon-update3.sql, SEBELUM push
alter table clubs add column if not exists badges text[] not null default '{}';
create table if not exists rewards (
  id bigserial primary key,
  badge text not null unique,
  level int not null check (level between 1 and 100)
);

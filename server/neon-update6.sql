-- Jalankan di Neon SQL Editor setelah neon-update5.sql, SEBELUM push
alter table clubs add column if not exists avatar text;
alter table clubs add column if not exists avatar_v int not null default 0;
alter table profiles add column if not exists club_tag bigint;

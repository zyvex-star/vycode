-- Jalankan di Neon SQL Editor setelah neon-update4.sql, SEBELUM push
alter table clubs add column if not exists banned boolean not null default false;
alter table clubs add column if not exists level_override int check (level_override between 1 and 100);

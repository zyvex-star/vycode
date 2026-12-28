-- Jalankan sekali di Neon SQL Editor SEBELUM push
alter table profiles add column if not exists avatar text;
alter table profiles add column if not exists avatar_v int not null default 0;
alter table profiles add column if not exists status text not null default '';
alter table profiles add column if not exists link text not null default '';

-- Jalankan di Neon SQL Editor SEBELUM push
alter table profiles add column if not exists links text not null default '';
update profiles set links = link where links = '' and link <> '';

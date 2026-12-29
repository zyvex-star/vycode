-- Batas percobaan masuk/daftar. Jalankan SEBELUM push
create table if not exists hits (key text not null, at timestamptz not null default now());
create index if not exists hits_key on hits (key, at);

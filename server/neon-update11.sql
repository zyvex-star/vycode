-- Jalankan di Neon SQL Editor SEBELUM push
alter table announcements add column if not exists type text not null default 'info';
alter table announcements add column if not exists popup boolean not null default false;
alter table announcements add column if not exists link text not null default '';

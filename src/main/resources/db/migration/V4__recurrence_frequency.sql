alter table recurring_series add column frequency varchar(10) default 'MENSAL' not null;
alter table entries add column frequency varchar(10) default 'MENSAL' not null;

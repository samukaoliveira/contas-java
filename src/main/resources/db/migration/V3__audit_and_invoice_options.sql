alter table audit_events add column before_state varchar(16000);
alter table audit_events add column after_state varchar(16000);
alter table carries add column interest numeric(14,2) default 0 not null;
alter table entries add column external_reference varchar(160);
alter table entries add column hidden_from_invoice boolean default false not null;
create unique index uq_entry_external_reference on entries(external_reference);
alter table recurring_series add column external_reference varchar(140);

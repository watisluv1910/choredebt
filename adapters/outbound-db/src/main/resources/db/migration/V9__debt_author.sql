alter table debts
    add column created_by INTEGER references persons (id);

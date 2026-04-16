CREATE SEQUENCE persons_id_seq
  START WITH 1
  INCREMENT BY 1
  NO MINVALUE
  NO MAXVALUE
  CACHE 1;

CREATE TABLE persons (
  id INTEGER PRIMARY KEY DEFAULT nextval('persons_id_seq'),
  name VARCHAR(255) NOT NULL,
  dative VARCHAR(255) NOT NULL,
  pwd_hash TEXT,
  group_id INTEGER NOT NULL,
  gender BOOLEAN
);

CREATE SEQUENCE debts_id_seq
  START WITH 1
  INCREMENT BY 1
  NO MINVALUE
  NO MAXVALUE
  CACHE 1;

CREATE TABLE debts (
  id BIGINT PRIMARY KEY DEFAULT nextval('debts_id_seq'),
  lender INTEGER NOT NULL,
  obligor INTEGER NOT NULL,
  amount BIGINT NOT NULL,
  reason VARCHAR(255) NOT NULL,
  created_at BIGINT NOT NULL,
  operation_type VARCHAR(255) NOT NULL,
  operation_id BIGINT NOT NULL,
  group_id INTEGER NOT NULL,
  FOREIGN KEY (lender) REFERENCES persons(id),
  FOREIGN KEY (obligor) REFERENCES persons(id)
);

CREATE INDEX idx_debts_lender ON debts(lender);
CREATE INDEX idx_debts_obligor ON debts(obligor);
CREATE INDEX idx_debts_group_id ON debts(group_id);
CREATE INDEX idx_persons_group_id ON persons(group_id);

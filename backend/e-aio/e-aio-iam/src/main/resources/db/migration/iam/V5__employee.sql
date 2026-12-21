CREATE TABLE eaio_iam.employee (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, employee_no VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL, gender VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN', birth_date DATE,
  hire_date DATE NOT NULL, leave_date DATE,
  employment_type VARCHAR(16) NOT NULL DEFAULT 'FULL_TIME',
  status VARCHAR(16) NOT NULL DEFAULT 'PROBATION',
  work_email VARCHAR(128), work_phone VARCHAR(32), description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_employee PRIMARY KEY (id),
  CONSTRAINT ck_employee_status CHECK (status IN ('PROBATION','ACTIVE','LEAVE','RESIGNED')),
  CONSTRAINT ck_employee_employment_type CHECK (employment_type IN ('FULL_TIME','PART_TIME','INTERN','OUTSOURCE')),
  CONSTRAINT fk_employee_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE UNIQUE INDEX uk_employee_no ON eaio_iam.employee (employee_no) WHERE deleted = false;
CREATE INDEX idx_employee_user ON eaio_iam.employee (user_id) WHERE deleted = false;
CREATE INDEX idx_employee_status_hire ON eaio_iam.employee (status, hire_date);
COMMENT ON TABLE eaio_iam.employee IS '员工任职主档（与 hr 的边界：薪酬/考勤在 P2 hr，本表只承载任职事实）';

CREATE TABLE eaio_iam.employee_sensitive (
  id BIGINT NOT NULL, employee_id BIGINT NOT NULL,
  id_card_cipher TEXT, id_card_hash CHAR(64), bank_account_cipher TEXT, bank_name VARCHAR(128), kid VARCHAR(32),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_employee_sensitive PRIMARY KEY (id),
  CONSTRAINT fk_employee_sensitive_employee FOREIGN KEY (employee_id) REFERENCES eaio_iam.employee (id)
);
CREATE UNIQUE INDEX uk_employee_sensitive_employee ON eaio_iam.employee_sensitive (employee_id) WHERE deleted = false;
CREATE UNIQUE INDEX uk_employee_sensitive_id_card_hash ON eaio_iam.employee_sensitive (id_card_hash) WHERE deleted = false AND id_card_hash IS NOT NULL;
COMMENT ON TABLE eaio_iam.employee_sensitive IS '员工高敏感字段（SRS 6.1 高敏感档）：密文 + 查重哈希，独立字段权限与保留策略';
COMMENT ON COLUMN eaio_iam.employee_sensitive.id_card_hash IS 'HMAC-SHA256(派生密钥, 明文证件号)，仅用于查重与等值查询，不可逆推';

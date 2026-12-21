CREATE TABLE eaio_iam.sod_rule (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
  severity VARCHAR(8) NOT NULL DEFAULT 'HIGH', scope_type VARCHAR(8) NOT NULL DEFAULT 'GLOBAL', org_id BIGINT,
  enforce BOOLEAN NOT NULL DEFAULT true, status VARCHAR(16) NOT NULL DEFAULT 'ENABLED', description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_sod_rule PRIMARY KEY (id),
  CONSTRAINT ck_sod_rule_severity CHECK (severity IN ('HIGH','MEDIUM')),
  CONSTRAINT ck_sod_rule_scope_type CHECK (scope_type IN ('GLOBAL','ORG')),
  CONSTRAINT ck_sod_rule_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_sod_rule_code ON eaio_iam.sod_rule (code) WHERE deleted = false;
CREATE INDEX idx_sod_rule_scope ON eaio_iam.sod_rule (scope_type, org_id) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.sod_rule IS 'SoD 互斥规则；enforce=false 为过渡期（仅告警不拦截），存量违规清理后置 true';

CREATE TABLE eaio_iam.sod_rule_permission (
  id BIGINT NOT NULL, rule_id BIGINT NOT NULL, permission_code VARCHAR(128) NOT NULL, mutual_group SMALLINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_sod_rule_permission PRIMARY KEY (id),
  CONSTRAINT ck_sod_rule_permission_group CHECK (mutual_group BETWEEN 1 AND 9),
  CONSTRAINT fk_sod_rule_permission_rule FOREIGN KEY (rule_id) REFERENCES eaio_iam.sod_rule (id)
);
CREATE UNIQUE INDEX uk_sod_rule_permission_rule_perm ON eaio_iam.sod_rule_permission (rule_id, permission_code) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.sod_rule_permission IS 'SoD 规则内权限分组：同一 rule 内不同 mutual_group 之间互斥，同组内不互斥';

CREATE TABLE eaio_iam.sod_exemption (
  id BIGINT NOT NULL, rule_id BIGINT NOT NULL, user_id BIGINT NOT NULL, reason VARCHAR(255) NOT NULL,
  approved_by BIGINT NOT NULL, valid_from TIMESTAMPTZ NOT NULL, valid_to TIMESTAMPTZ NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_sod_exemption PRIMARY KEY (id),
  CONSTRAINT ck_sod_exemption_status CHECK (status IN ('ACTIVE','EXPIRED','REVOKED')),
  CONSTRAINT fk_sod_exemption_rule FOREIGN KEY (rule_id) REFERENCES eaio_iam.sod_rule (id),
  CONSTRAINT fk_sod_exemption_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE INDEX idx_sod_exemption_user ON eaio_iam.sod_exemption (user_id, status);
CREATE INDEX idx_sod_exemption_valid_to ON eaio_iam.sod_exemption (status, valid_to);
COMMENT ON TABLE eaio_iam.sod_exemption IS 'SoD 豁免（有期限 + 审批人 + 理由）；到期由任务置 EXPIRED 并产生复核待办';

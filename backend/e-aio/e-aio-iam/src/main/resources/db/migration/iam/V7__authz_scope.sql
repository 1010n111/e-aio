CREATE TABLE eaio_iam.data_scope_resource (
  id BIGINT NOT NULL, resource_code VARCHAR(64) NOT NULL, table_name VARCHAR(64) NOT NULL,
  org_column VARCHAR(64), owner_column VARCHAR(64), dept_column VARCHAR(64),
  max_scope VARCHAR(16) NOT NULL DEFAULT 'ORG_AND_SUB', enabled BOOLEAN NOT NULL DEFAULT true,
  description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_data_scope_resource PRIMARY KEY (id),
  CONSTRAINT ck_data_scope_resource_max_scope CHECK (max_scope IN ('SELF','DEPT','DEPT_AND_SUB','ORG','ORG_AND_SUB','ALL','CUSTOM'))
);
CREATE UNIQUE INDEX uk_data_scope_resource_code ON eaio_iam.data_scope_resource (resource_code) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.data_scope_resource IS '数据权限资源白名单：只有登记且 enabled 的表参与 SQL 改写（未登记=不注入）';
COMMENT ON COLUMN eaio_iam.data_scope_resource.table_name IS '物理表名；启动期校验其与 org_column/owner_column 在 information_schema 中存在，缺失即启动失败';

CREATE TABLE eaio_iam.data_scope_rule (
  id BIGINT NOT NULL, subject_type VARCHAR(8) NOT NULL, subject_id BIGINT NOT NULL,
  resource_code VARCHAR(64) NOT NULL, scope_type VARCHAR(16) NOT NULL, custom_org_ids TEXT,
  effect VARCHAR(8) NOT NULL DEFAULT 'ALLOW', priority INT NOT NULL DEFAULT 0,
  valid_from TIMESTAMPTZ, valid_to TIMESTAMPTZ, description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_data_scope_rule PRIMARY KEY (id),
  CONSTRAINT ck_data_scope_rule_subject_type CHECK (subject_type IN ('ROLE','USER')),
  CONSTRAINT ck_data_scope_rule_scope_type CHECK (scope_type IN ('SELF','DEPT','DEPT_AND_SUB','ORG','ORG_AND_SUB','ALL','CUSTOM')),
  CONSTRAINT ck_data_scope_rule_effect CHECK (effect IN ('ALLOW','DENY'))
);
CREATE INDEX idx_data_scope_rule_subject ON eaio_iam.data_scope_rule (subject_type, subject_id) WHERE deleted = false;
CREATE INDEX idx_data_scope_rule_resource ON eaio_iam.data_scope_rule (resource_code) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.data_scope_rule IS '数据范围规则（主体可为角色或用户；同主体同资源多条取并集，DENY 优先）';
COMMENT ON COLUMN eaio_iam.data_scope_rule.custom_org_ids IS '仅 CUSTOM 使用：组织 id 的 JSON 数组文本（TEXT 而非 JSONB，信创留口）';

CREATE TABLE eaio_iam.field_permission (
  id BIGINT NOT NULL, role_id BIGINT NOT NULL, resource_code VARCHAR(64) NOT NULL,
  field_name VARCHAR(64) NOT NULL, visible BOOLEAN NOT NULL DEFAULT true, editable BOOLEAN NOT NULL DEFAULT true,
  mask_type VARCHAR(16) NOT NULL DEFAULT 'NONE',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_field_permission PRIMARY KEY (id),
  CONSTRAINT ck_field_permission_mask_type CHECK (mask_type IN ('NONE','PHONE','ID_CARD','BANK_CARD','EMAIL','NAME','FULL')),
  CONSTRAINT fk_field_permission_role FOREIGN KEY (role_id) REFERENCES eaio_iam.role (id)
);
CREATE UNIQUE INDEX uk_field_permission_role_res_field ON eaio_iam.field_permission (role_id, resource_code, field_name) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.field_permission IS '字段级权限（角色 × 资源 × 字段）：序列化前统一裁剪/掩码，禁止各模块自行裁剪';

CREATE TABLE eaio_iam.abac_policy (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
  resource_code VARCHAR(64) NOT NULL, action VARCHAR(64) NOT NULL,
  effect VARCHAR(8) NOT NULL, condition_text TEXT NOT NULL, priority INT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED', description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_abac_policy PRIMARY KEY (id),
  CONSTRAINT ck_abac_policy_effect CHECK (effect IN ('PERMIT','DENY')),
  CONSTRAINT ck_abac_policy_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_abac_policy_code ON eaio_iam.abac_policy (code) WHERE deleted = false;
CREATE INDEX idx_abac_policy_target ON eaio_iam.abac_policy (resource_code, action, status) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.abac_policy IS 'ABAC 属性策略（动作级判定，不做行过滤）；action 支持通配 *';
COMMENT ON COLUMN eaio_iam.abac_policy.condition_text IS '条件 DSL 的 JSON 文本：{"all":[…],"any":[…],"none":[…]}，操作符白名单见 3.7.2（禁 REGEX）';

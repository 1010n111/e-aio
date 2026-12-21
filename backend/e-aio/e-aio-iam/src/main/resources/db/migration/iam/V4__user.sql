CREATE TABLE eaio_iam.sys_user (
  id BIGINT NOT NULL, username VARCHAR(64) NOT NULL, nickname VARCHAR(64), real_name VARCHAR(64),
  mobile VARCHAR(32), email VARCHAR(128),
  user_type VARCHAR(16) NOT NULL DEFAULT 'PERSON', status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  password_hash VARCHAR(255), password_updated_at TIMESTAMPTZ, must_change_password BOOLEAN NOT NULL DEFAULT false,
  mfa_enabled BOOLEAN NOT NULL DEFAULT false, mfa_secret TEXT, mfa_secret_kid VARCHAR(32), mfa_enrolled_at TIMESTAMPTZ,
  source VARCHAR(16) NOT NULL DEFAULT 'LOCAL', external_id VARCHAR(255),
  super_admin BOOLEAN NOT NULL DEFAULT false, token_version INT NOT NULL DEFAULT 0,
  fail_count INT NOT NULL DEFAULT 0, locked_until TIMESTAMPTZ,
  last_login_at TIMESTAMPTZ, last_login_ip VARCHAR(64), remark VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_sys_user PRIMARY KEY (id),
  CONSTRAINT ck_sys_user_user_type CHECK (user_type IN ('PERSON','SERVICE')),
  CONSTRAINT ck_sys_user_status CHECK (status IN ('PENDING','ACTIVE','LOCKED','DISABLED')),
  CONSTRAINT ck_sys_user_source CHECK (source IN ('LOCAL','LDAP','SSO'))
);
CREATE UNIQUE INDEX uk_sys_user_username ON eaio_iam.sys_user (username) WHERE deleted = false;
CREATE UNIQUE INDEX uk_sys_user_mobile ON eaio_iam.sys_user (mobile) WHERE deleted = false AND mobile IS NOT NULL;
CREATE UNIQUE INDEX uk_sys_user_email ON eaio_iam.sys_user (email) WHERE deleted = false AND email IS NOT NULL;
CREATE UNIQUE INDEX uk_sys_user_external ON eaio_iam.sys_user (source, external_id) WHERE deleted = false AND external_id IS NOT NULL;
CREATE INDEX idx_sys_user_status ON eaio_iam.sys_user (status) WHERE deleted = false;
CREATE INDEX idx_sys_user_real_name ON eaio_iam.sys_user (real_name);
COMMENT ON TABLE eaio_iam.sys_user IS '用户主档（登录主体）；表名带 sys_ 前缀因 user 是 PostgreSQL 保留字';
COMMENT ON COLUMN eaio_iam.sys_user.password_hash IS 'DelegatingPasswordEncoder 前缀形态：{argon2} 默认，{bcrypt} 为兼容升级位（登录时透明 rehash）';
COMMENT ON COLUMN eaio_iam.sys_user.mfa_secret IS 'TOTP 秘钥密文，格式 v1:<kid>:<b64(iv)>:<b64(ct+tag)>，AES-256-GCM';
COMMENT ON COLUMN eaio_iam.sys_user.token_version IS '用户级令牌版本；自增即让该用户全部 access token 立即失效';

CREATE TABLE eaio_iam.user_org (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, org_id BIGINT NOT NULL, position_id BIGINT,
  is_primary BOOLEAN NOT NULL DEFAULT false, status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  start_date DATE, end_date DATE,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_user_org PRIMARY KEY (id),
  CONSTRAINT ck_user_org_status CHECK (status IN ('PENDING','ACTIVE','SUSPENDED')),
  CONSTRAINT fk_user_org_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id),
  CONSTRAINT fk_user_org_org FOREIGN KEY (org_id) REFERENCES eaio_iam.org_node (id)
);
CREATE UNIQUE INDEX uk_user_org_user_org ON eaio_iam.user_org (user_id, org_id) WHERE deleted = false;
CREATE UNIQUE INDEX uk_user_org_primary ON eaio_iam.user_org (user_id) WHERE is_primary AND deleted = false;
CREATE INDEX idx_user_org_org ON eaio_iam.user_org (org_id) WHERE deleted = false;
CREATE INDEX idx_user_org_position ON eaio_iam.user_org (position_id) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.user_org IS '用户与组织的挂载（多组织兼任，FR-HR-08）；同用户至多一条 is_primary=true';

CREATE TABLE eaio_iam.user_password_history (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, password_hash VARCHAR(255) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT,
  CONSTRAINT pk_user_password_history PRIMARY KEY (id),
  CONSTRAINT fk_user_password_history_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE INDEX idx_user_password_history_user ON eaio_iam.user_password_history (user_id, created_at DESC);
COMMENT ON TABLE eaio_iam.user_password_history IS '口令历史（append-only，防重用最近 N 次；超出 N 条的旧记录按清理任务删除）';

CREATE TABLE eaio_iam.mfa_recovery_code (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, code_hash CHAR(64) NOT NULL, used_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT,
  CONSTRAINT pk_mfa_recovery_code PRIMARY KEY (id),
  CONSTRAINT fk_mfa_recovery_code_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE INDEX idx_mfa_recovery_code_user ON eaio_iam.mfa_recovery_code (user_id) WHERE used_at IS NULL;
COMMENT ON TABLE eaio_iam.mfa_recovery_code IS 'MFA 恢复码（SHA-256 哈希存储，一次性；重新生成时删除旧码）';

CREATE TABLE eaio_iam.auth_session (
  id BIGINT NOT NULL, sid VARCHAR(64) NOT NULL, user_id BIGINT NOT NULL, org_id BIGINT,
  refresh_family_id VARCHAR(64) NOT NULL, login_type VARCHAR(16) NOT NULL DEFAULT 'PASSWORD',
  device VARCHAR(128), user_agent VARCHAR(255), login_ip VARCHAR(64),
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', revoked_reason VARCHAR(32),
  last_seen_at TIMESTAMPTZ, expires_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_auth_session PRIMARY KEY (id),
  CONSTRAINT ck_auth_session_status CHECK (status IN ('ACTIVE','REVOKED','EXPIRED')),
  CONSTRAINT ck_auth_session_login_type CHECK (login_type IN ('PASSWORD','MFA','OIDC','SAML2','LDAP','CLIENT')),
  CONSTRAINT fk_auth_session_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE UNIQUE INDEX uk_auth_session_sid ON eaio_iam.auth_session (sid);
CREATE INDEX idx_auth_session_user ON eaio_iam.auth_session (user_id, status);
CREATE INDEX idx_auth_session_org ON eaio_iam.auth_session (org_id, status);
CREATE INDEX idx_auth_session_expire ON eaio_iam.auth_session (status, expires_at);
COMMENT ON TABLE eaio_iam.auth_session IS '登录会话（多设备）；Redis 键 eaio:{env}:iam:session:{sid} 为在线判定快路径，本表为真源';

CREATE TABLE eaio_iam.auth_refresh_token (
  id BIGINT NOT NULL, session_id BIGINT NOT NULL, family_id VARCHAR(64) NOT NULL,
  token_hash CHAR(64) NOT NULL, parent_hash CHAR(64), rotated_to CHAR(64),
  issued_at TIMESTAMPTZ NOT NULL, expires_at TIMESTAMPTZ NOT NULL, used_at TIMESTAMPTZ,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT,
  CONSTRAINT pk_auth_refresh_token PRIMARY KEY (id),
  CONSTRAINT ck_auth_refresh_token_status CHECK (status IN ('ACTIVE','USED','REVOKED')),
  CONSTRAINT fk_auth_refresh_token_session FOREIGN KEY (session_id) REFERENCES eaio_iam.auth_session (id)
);
CREATE UNIQUE INDEX uk_auth_refresh_token_hash ON eaio_iam.auth_refresh_token (token_hash);
CREATE INDEX idx_auth_refresh_token_family ON eaio_iam.auth_refresh_token (family_id, status);
CREATE INDEX idx_auth_refresh_token_session ON eaio_iam.auth_refresh_token (session_id);
COMMENT ON TABLE eaio_iam.auth_refresh_token IS '刷新令牌链（只存 SHA-256 哈希）：used_at 非空再次出现 = 令牌泄漏 → 撤销整个 family';

CREATE TABLE eaio_iam.login_attempt (
  id BIGINT NOT NULL, username VARCHAR(64), user_id BIGINT, org_id BIGINT,
  result VARCHAR(16) NOT NULL, reason VARCHAR(64), ip VARCHAR(64), user_agent VARCHAR(255), trace_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_login_attempt PRIMARY KEY (id),
  CONSTRAINT ck_login_attempt_result CHECK (result IN ('SUCCESS','FAIL_PASSWORD','FAIL_LOCKED','FAIL_CAPTCHA','FAIL_MFA','FAIL_DISABLED','FAIL_IDP'))
);
CREATE INDEX idx_login_attempt_username_time ON eaio_iam.login_attempt (username, created_at DESC);
CREATE INDEX idx_login_attempt_ip_time ON eaio_iam.login_attempt (ip, created_at DESC);
COMMENT ON TABLE eaio_iam.login_attempt IS '登录尝试流水（append-only）；本地只做安全分析与取证，完整审计归 audit（M4）';

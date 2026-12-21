CREATE TABLE eaio_iam.sso_config (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
  protocol VARCHAR(8) NOT NULL, issuer_uri VARCHAR(512), client_id VARCHAR(255), client_secret_cipher TEXT,
  metadata_xml TEXT, entity_id VARCHAR(255), acs_url VARCHAR(512), scopes VARCHAR(255),
  attribute_mapping TEXT, domain VARCHAR(128), org_id BIGINT,
  auto_create_user BOOLEAN NOT NULL DEFAULT false, enabled BOOLEAN NOT NULL DEFAULT true, kid VARCHAR(32),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_sso_config PRIMARY KEY (id),
  CONSTRAINT ck_sso_config_protocol CHECK (protocol IN ('OIDC','SAML2'))
);
CREATE UNIQUE INDEX uk_sso_config_code ON eaio_iam.sso_config (code) WHERE deleted = false;
CREATE INDEX idx_sso_config_domain ON eaio_iam.sso_config (domain) WHERE deleted = false AND enabled;
COMMENT ON TABLE eaio_iam.sso_config IS 'SSO 身份源（SP 侧配置）；client_secret_cipher 为 AES-GCM 密文，永不出现在响应中';
COMMENT ON COLUMN eaio_iam.sso_config.attribute_mapping IS '属性映射 JSON，如 {"dept":"department","mobile":"phone_number"}；只映射到非主档字段';

CREATE TABLE eaio_iam.ldap_config (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL, url VARCHAR(512) NOT NULL,
  base_dn VARCHAR(255) NOT NULL, bind_dn VARCHAR(255), bind_password_cipher TEXT, kid VARCHAR(32),
  user_filter VARCHAR(255) NOT NULL, attribute_mapping TEXT,
  sync_mode VARCHAR(16) NOT NULL DEFAULT 'ON_LOGIN', sync_cron VARCHAR(64),
  auto_create_user BOOLEAN NOT NULL DEFAULT false, enabled BOOLEAN NOT NULL DEFAULT true, last_sync_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_ldap_config PRIMARY KEY (id),
  CONSTRAINT ck_ldap_config_sync_mode CHECK (sync_mode IN ('ON_LOGIN','SCHEDULED','DISABLED'))
);
CREATE UNIQUE INDEX uk_ldap_config_code ON eaio_iam.ldap_config (code) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.ldap_config IS 'LDAP 目录配置；url 强制 ldaps://；bind_password_cipher 为 AES-GCM 密文';
COMMENT ON COLUMN eaio_iam.ldap_config.user_filter IS '用户过滤器（含 {0} 占位，如 (sAMAccountName={0})）；禁止拼接未转义的用户输入';

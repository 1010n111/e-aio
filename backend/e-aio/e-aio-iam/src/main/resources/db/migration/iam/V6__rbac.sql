CREATE TABLE eaio_iam.role (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
  parent_id BIGINT, inherit_mode VARCHAR(32) NOT NULL DEFAULT 'INHERIT_AND_OVERRIDE',
  is_template BOOLEAN NOT NULL DEFAULT false, org_scope_id BIGINT,
  role_type VARCHAR(16) NOT NULL DEFAULT 'CUSTOM', sort_order INT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED', description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_role PRIMARY KEY (id),
  CONSTRAINT ck_role_status CHECK (status IN ('ENABLED','DISABLED')),
  CONSTRAINT ck_role_type CHECK (role_type IN ('SYSTEM','TEMPLATE','CUSTOM')),
  CONSTRAINT ck_role_inherit_mode CHECK (inherit_mode IN ('INHERIT_ONLY','INHERIT_AND_OVERRIDE','NO_INHERIT')),
  CONSTRAINT fk_role_parent FOREIGN KEY (parent_id) REFERENCES eaio_iam.role (id)
);
CREATE UNIQUE INDEX uk_role_code ON eaio_iam.role (code) WHERE deleted = false;
CREATE INDEX idx_role_parent ON eaio_iam.role (parent_id) WHERE deleted = false;
CREATE INDEX idx_role_org_scope ON eaio_iam.role (org_scope_id) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.role IS '角色（单亲继承 parent_id ≤ 5 层；is_template=true 为集团模板，不可直接分配给用户）';

CREATE TABLE eaio_iam.permission (
  id BIGINT NOT NULL, code VARCHAR(128) NOT NULL, name VARCHAR(128) NOT NULL,
  perm_type VARCHAR(16) NOT NULL, parent_id BIGINT, module VARCHAR(32) NOT NULL,
  resource_code VARCHAR(64), route_path VARCHAR(255), icon VARCHAR(64),
  sort_order INT NOT NULL DEFAULT 0, status VARCHAR(16) NOT NULL DEFAULT 'ENABLED', description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_permission PRIMARY KEY (id),
  CONSTRAINT ck_permission_perm_type CHECK (perm_type IN ('MENU','BUTTON','API','DATA')),
  CONSTRAINT ck_permission_status CHECK (status IN ('ENABLED','DISABLED')),
  CONSTRAINT fk_permission_parent FOREIGN KEY (parent_id) REFERENCES eaio_iam.permission (id)
);
CREATE UNIQUE INDEX uk_permission_code ON eaio_iam.permission (code) WHERE deleted = false;
CREATE INDEX idx_permission_parent ON eaio_iam.permission (parent_id) WHERE deleted = false;
CREATE INDEX idx_permission_module ON eaio_iam.permission (module, perm_type) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.permission IS '权限点（全局元数据，不区分组织）；perm_type=MENU 的节点同时构成前端菜单树';
COMMENT ON COLUMN eaio_iam.permission.resource_code IS '可选：关联数据权限资源码（data_scope_resource.resource_code），DATA 类权限点使用';

CREATE TABLE eaio_iam.role_permission (
  id BIGINT NOT NULL, role_id BIGINT NOT NULL, permission_id BIGINT NOT NULL,
  effect VARCHAR(8) NOT NULL DEFAULT 'GRANT',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_role_permission PRIMARY KEY (id),
  CONSTRAINT ck_role_permission_effect CHECK (effect IN ('GRANT','REVOKE')),
  CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES eaio_iam.role (id),
  CONSTRAINT fk_role_permission_permission FOREIGN KEY (permission_id) REFERENCES eaio_iam.permission (id)
);
CREATE UNIQUE INDEX uk_role_permission_role_perm ON eaio_iam.role_permission (role_id, permission_id) WHERE deleted = false;
CREATE INDEX idx_role_permission_permission ON eaio_iam.role_permission (permission_id);
COMMENT ON TABLE eaio_iam.role_permission IS '角色-权限点；effect=REVOKE 用于子角色覆盖父角色（继承求值时 REVOKE 优先）';

CREATE TABLE eaio_iam.user_role (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, org_scope_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', start_at TIMESTAMPTZ, end_at TIMESTAMPTZ,
  granted_by BIGINT, granted_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_user_role PRIMARY KEY (id),
  CONSTRAINT ck_user_role_status CHECK (status IN ('ACTIVE','REVOKED')),
  CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id),
  CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES eaio_iam.role (id)
);
CREATE UNIQUE INDEX uk_user_role_active ON eaio_iam.user_role (user_id, role_id, coalesce(org_scope_id, 0)) WHERE status = 'ACTIVE' AND deleted = false;
CREATE INDEX idx_user_role_user ON eaio_iam.user_role (user_id) WHERE status = 'ACTIVE' AND deleted = false;
CREATE INDEX idx_user_role_role ON eaio_iam.user_role (role_id);
COMMENT ON TABLE eaio_iam.user_role IS '用户-角色授权（org_scope_id 为 NULL 表示全局生效；start_at/end_at 支持临时授权）';

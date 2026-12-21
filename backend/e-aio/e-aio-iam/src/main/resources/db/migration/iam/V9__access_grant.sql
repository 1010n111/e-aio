CREATE TABLE eaio_iam.access_grant (
  id BIGINT NOT NULL, grantee_user_id BIGINT NOT NULL,
  grant_type VARCHAR(24) NOT NULL, resource_code VARCHAR(64) NOT NULL, business_id VARCHAR(64),
  org_ids TEXT, valid_from TIMESTAMPTZ NOT NULL, valid_to TIMESTAMPTZ NOT NULL,
  granted_by BIGINT NOT NULL, reason VARCHAR(255), status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_access_grant PRIMARY KEY (id),
  CONSTRAINT ck_access_grant_type CHECK (grant_type IN ('APPROVAL_CROSS_ORG','TEMP_DATA_SCOPE','DELEGATION')),
  CONSTRAINT ck_access_grant_status CHECK (status IN ('ACTIVE','EXPIRED','REVOKED')),
  CONSTRAINT fk_access_grant_grantee FOREIGN KEY (grantee_user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE INDEX idx_access_grant_grantee ON eaio_iam.access_grant (grantee_user_id, resource_code, status);
CREATE INDEX idx_access_grant_business ON eaio_iam.access_grant (resource_code, business_id) WHERE business_id IS NOT NULL;
CREATE INDEX idx_access_grant_expire ON eaio_iam.access_grant (status, valid_to);
COMMENT ON TABLE eaio_iam.access_grant IS '显式授权：跨公司审批（business_id 粒度）、临时数据范围、委托；过期由 JobHandler code=iam.access-grant.expire 处理';
COMMENT ON COLUMN eaio_iam.access_grant.business_id IS '业务主键；非空表示只放开"这一条/这一批"数据，为空表示放开该资源（仅 TEMP_DATA_SCOPE 允许）';

CREATE TABLE eaio_iam.position (
  id BIGINT NOT NULL, code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL,
  position_level SMALLINT, position_category VARCHAR(32), headcount_limit INT,
  sort_order INT NOT NULL DEFAULT 0, status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_position PRIMARY KEY (id),
  CONSTRAINT ck_position_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_position_code ON eaio_iam.position (code) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.position IS '岗位主档（组织维度的编制单位，不承载权限；权限只经角色获得）';

CREATE TABLE eaio_iam.org_position (
  id BIGINT NOT NULL, org_id BIGINT NOT NULL, position_id BIGINT NOT NULL,
  headcount INT NOT NULL DEFAULT 0, sort_order INT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_org_position PRIMARY KEY (id),
  CONSTRAINT ck_org_position_status CHECK (status IN ('ENABLED','DISABLED')),
  CONSTRAINT fk_org_position_org FOREIGN KEY (org_id) REFERENCES eaio_iam.org_node (id),
  CONSTRAINT fk_org_position_position FOREIGN KEY (position_id) REFERENCES eaio_iam.position (id)
);
CREATE UNIQUE INDEX uk_org_position_org_position ON eaio_iam.org_position (org_id, position_id) WHERE deleted = false;
CREATE INDEX idx_org_position_position ON eaio_iam.org_position (position_id);
COMMENT ON TABLE eaio_iam.org_position IS '岗位与组织的挂载（编制/职数）；在职人数不落库，实时按 user_org 统计';

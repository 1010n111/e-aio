CREATE TABLE eaio_iam.org_node (
  id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL, name VARCHAR(128) NOT NULL, short_name VARCHAR(64),
  node_type VARCHAR(16) NOT NULL, parent_id BIGINT, path VARCHAR(512) NOT NULL,
  level SMALLINT NOT NULL DEFAULT 0, sort_order INT NOT NULL DEFAULT 0,
  lifecycle VARCHAR(16) NOT NULL DEFAULT 'PREPARING', manager_user_id BIGINT,
  cost_center VARCHAR(64), start_date DATE, end_date DATE, description VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0, deleted BOOLEAN NOT NULL DEFAULT false,
  CONSTRAINT pk_org_node PRIMARY KEY (id),
  CONSTRAINT ck_org_node_node_type CHECK (node_type IN ('GROUP','COMPANY','DEPT','TEAM')),
  CONSTRAINT ck_org_node_lifecycle CHECK (lifecycle IN ('PREPARING','ACTIVE','DEREGISTERED','ARCHIVED')),
  CONSTRAINT fk_org_node_parent FOREIGN KEY (parent_id) REFERENCES eaio_iam.org_node (id)
);
CREATE UNIQUE INDEX uk_org_node_code ON eaio_iam.org_node (code) WHERE deleted = false;
CREATE INDEX idx_org_node_parent ON eaio_iam.org_node (parent_id) WHERE deleted = false;
CREATE INDEX idx_org_node_path ON eaio_iam.org_node (path varchar_pattern_ops);
CREATE INDEX idx_org_node_type_lifecycle ON eaio_iam.org_node (node_type, lifecycle) WHERE deleted = false;
COMMENT ON TABLE eaio_iam.org_node IS '组织节点（无限级组织树：集团/公司/部门/团队）';
COMMENT ON COLUMN eaio_iam.org_node.path IS '物化路径，形如 /1/5/23/（含自身，首尾斜杠）；子树查询用 path LIKE ''前缀%''';
COMMENT ON COLUMN eaio_iam.org_node.lifecycle IS '生命周期：PREPARING 筹备 / ACTIVE 运营 / DEREGISTERED 注销 / ARCHIVED 归档（只读终态）';

CREATE TABLE eaio_iam.org_node_path (
  ancestor_id BIGINT NOT NULL, descendant_id BIGINT NOT NULL, depth SMALLINT NOT NULL,
  CONSTRAINT pk_org_node_path PRIMARY KEY (ancestor_id, descendant_id),
  CONSTRAINT ck_org_node_path_depth CHECK (depth >= 0)
);
CREATE INDEX idx_org_node_path_descendant ON eaio_iam.org_node_path (descendant_id, depth);
COMMENT ON TABLE eaio_iam.org_node_path IS '组织闭包表（派生数据，应用层单事务维护；不带审计列与逻辑删除，随主表重建）';
COMMENT ON COLUMN eaio_iam.org_node_path.depth IS '祖先到后代的边数；depth=0 表示自身行';

CREATE TABLE eaio_iam.org_lifecycle_log (
  id BIGINT NOT NULL, node_id BIGINT NOT NULL, from_state VARCHAR(16), to_state VARCHAR(16) NOT NULL,
  reason VARCHAR(255), affected_user_count INT NOT NULL DEFAULT 0, handover_to_org_id BIGINT,
  operator_id BIGINT, created_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_org_lifecycle_log PRIMARY KEY (id),
  CONSTRAINT fk_org_lifecycle_log_node FOREIGN KEY (node_id) REFERENCES eaio_iam.org_node (id)
);
CREATE INDEX idx_org_lifecycle_log_node ON eaio_iam.org_lifecycle_log (node_id, created_at DESC);
COMMENT ON TABLE eaio_iam.org_lifecycle_log IS '组织生命周期流转流水（append-only）：注销/归档的影响面与数据交接对象留痕';

CREATE TABLE eaio_iam.permission_snapshot (
  id BIGINT NOT NULL, user_id BIGINT NOT NULL, org_id BIGINT NOT NULL, permissions_version INT NOT NULL,
  permission_codes TEXT NOT NULL, data_scope_summary TEXT, field_permission_summary TEXT,
  computed_at TIMESTAMPTZ NOT NULL, expires_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, created_by BIGINT, updated_at TIMESTAMPTZ, updated_by BIGINT,
  version INT NOT NULL DEFAULT 0,
  CONSTRAINT pk_permission_snapshot PRIMARY KEY (id),
  CONSTRAINT fk_permission_snapshot_user FOREIGN KEY (user_id) REFERENCES eaio_iam.sys_user (id)
);
CREATE UNIQUE INDEX uk_permission_snapshot_user_org ON eaio_iam.permission_snapshot (user_id, org_id);
COMMENT ON TABLE eaio_iam.permission_snapshot IS '权限快照（派生表，Redis 之外的可重建副本）：Redis 全丢时可回源重建，无需重算全部用户';

CREATE TABLE eaio_mdm.md_instance (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(256) NOT NULL,
    name_norm VARCHAR(256) NOT NULL,
    category_id BIGINT,
    org_id BIGINT,
    visibility VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    attrs JSONB NOT NULL DEFAULT '{}'::jsonb,
    effective_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ,
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_instance_visibility CHECK ((visibility = 'GLOBAL' AND org_id IS NULL) OR (visibility = 'ORG' AND org_id IS NOT NULL)),
    CONSTRAINT ck_md_instance_status CHECK (status IN ('DRAFT','PENDING','ACTIVE','DISABLED','ARCHIVED','MERGED'))
);
CREATE UNIQUE INDEX uk_md_instance_type_code ON eaio_mdm.md_instance (type_id, code) WHERE deleted = false;
CREATE INDEX idx_md_instance_type_status ON eaio_mdm.md_instance (type_code, status);
CREATE INDEX idx_md_instance_org ON eaio_mdm.md_instance (type_code, org_id, status);
CREATE INDEX idx_md_instance_category ON eaio_mdm.md_instance (type_id, category_id);
CREATE INDEX idx_md_instance_name_norm ON eaio_mdm.md_instance (type_id, name_norm);
CREATE INDEX idx_md_instance_attrs ON eaio_mdm.md_instance USING GIN (attrs jsonb_path_ops);
COMMENT ON TABLE eaio_mdm.md_instance IS '主数据实例：编码、名称、分类、所属组织、可见性、状态与动态属性（attrs JSONB）';
COMMENT ON COLUMN eaio_mdm.md_instance.org_id IS '所属组织；visibility=GLOBAL 时为 NULL（集团统一）';
COMMENT ON COLUMN eaio_mdm.md_instance.visibility IS 'GLOBAL=全组织可见；ORG=所属组织及其子树可见';
COMMENT ON COLUMN eaio_mdm.md_instance.name_norm IS '查重归一化名称（NFKC/小写/去空白与标点）';
COMMENT ON COLUMN eaio_mdm.md_instance.attrs IS '动态属性值（键为 attr_code，值为按属性类型解析后的 JSON）';

CREATE TABLE eaio_mdm.md_instance_key (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    instance_id BIGINT NOT NULL,
    attr_code VARCHAR(64) NOT NULL,
    value_norm VARCHAR(512) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_instance_key_value ON eaio_mdm.md_instance_key (type_id, attr_code, value_norm);
CREATE INDEX idx_md_instance_key_instance ON eaio_mdm.md_instance_key (instance_id);
COMMENT ON TABLE eaio_mdm.md_instance_key IS '唯一属性键（派生表）：仅 unique_flag=true 的属性写入，唯一索引保证按类型全局唯一';
COMMENT ON COLUMN eaio_mdm.md_instance_key.value_norm IS '归一化值（字符串 trim/lower/压缩空白；数值去尾零；日期 ISO）';

CREATE TABLE eaio_mdm.md_instance_alias (
    id BIGINT PRIMARY KEY,
    old_instance_id BIGINT NOT NULL,
    new_instance_id BIGINT NOT NULL,
    merged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    merged_by BIGINT,
    reason VARCHAR(500)
);
CREATE UNIQUE INDEX uk_md_instance_alias_old ON eaio_mdm.md_instance_alias (old_instance_id);
CREATE INDEX idx_md_instance_alias_new ON eaio_mdm.md_instance_alias (new_instance_id);
COMMENT ON TABLE eaio_mdm.md_instance_alias IS '合并别名（只追加）：旧实例 ID 重定向到保留者；读取时沿链解析';

CREATE TABLE eaio_mdm.md_change (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    before_json JSONB,
    after_json JSONB NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    approval_instance_id BIGINT,
    applicant_id BIGINT NOT NULL,
    org_id BIGINT,
    applied_at TIMESTAMPTZ,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_change_type CHECK (change_type IN ('CREATE','UPDATE','MERGE')),
    CONSTRAINT ck_md_change_status CHECK (status IN ('PENDING','APPLIED','REJECTED','WITHDRAWN','FAILED'))
);
CREATE UNIQUE INDEX uk_md_change_approval ON eaio_mdm.md_change (approval_instance_id) WHERE approval_instance_id IS NOT NULL;
CREATE INDEX idx_md_change_instance ON eaio_mdm.md_change (instance_id, created_at DESC);
CREATE INDEX idx_md_change_status ON eaio_mdm.md_change (status, created_at);
COMMENT ON TABLE eaio_mdm.md_change IS '变更申请（审批）：新增/修改/合并的前后快照与审批实例 ID；审批回写只认 ApprovalCompletedEvent';

CREATE TABLE eaio_mdm.md_change_log (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    before_json JSONB,
    after_json JSONB,
    operator_id BIGINT,
    org_id BIGINT,
    reason VARCHAR(500),
    trace_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_md_change_log_type CHECK (change_type IN ('CREATE','UPDATE','DISABLE','ENABLE','ARCHIVE','MERGE'))
);
CREATE INDEX idx_md_change_log_instance ON eaio_mdm.md_change_log (instance_id, created_at DESC, id DESC);
COMMENT ON TABLE eaio_mdm.md_change_log IS '实例变更日志：状态动作与内容变更的追加记录';

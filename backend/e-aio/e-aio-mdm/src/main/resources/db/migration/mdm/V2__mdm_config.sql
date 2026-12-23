-- P1-7 mdm V2：主数据配置表（类型/属性/分类/编码规则/序列）。
-- 反向 SQL：DROP TABLE IF EXISTS eaio_mdm.md_code_sequence, eaio_mdm.md_code_rule, eaio_mdm.md_category, eaio_mdm.md_attribute, eaio_mdm.md_type;（仅开发/测试；生产按 ADR-0002 前滚修复）
CREATE TABLE eaio_mdm.md_type (
    id BIGINT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    description VARCHAR(500),
    maintain_scope VARCHAR(32) NOT NULL,
    approval_required BOOLEAN NOT NULL DEFAULT false,
    dedup_enabled BOOLEAN NOT NULL DEFAULT false,
    dedup_keys JSONB NOT NULL DEFAULT '[]'::jsonb,
    code_rule_enabled BOOLEAN NOT NULL DEFAULT false,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_type_maintain_scope CHECK (maintain_scope IN ('GLOBAL','ORG','ORG_AND_SUB')),
    CONSTRAINT ck_md_type_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_type_code ON eaio_mdm.md_type (code) WHERE deleted = false;
COMMENT ON TABLE eaio_mdm.md_type IS '主数据类型定义：维护范围、审批/查重/编码规则开关';
COMMENT ON COLUMN eaio_mdm.md_type.maintain_scope IS 'GLOBAL=仅集团根组织；ORG=仅本组织；ORG_AND_SUB=本组织及下级';
COMMENT ON COLUMN eaio_mdm.md_type.dedup_keys IS '参与查重的属性编码数组（JSONB 字符串数组，最多 5 个）';

CREATE TABLE eaio_mdm.md_attribute (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    attr_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    data_type VARCHAR(32) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT false,
    unique_flag BOOLEAN NOT NULL DEFAULT false,
    editable BOOLEAN NOT NULL DEFAULT true,
    default_value VARCHAR(500),
    validation JSONB NOT NULL DEFAULT '{}'::jsonb,
    unit VARCHAR(32),
    sensitive BOOLEAN NOT NULL DEFAULT false,
    indexed BOOLEAN NOT NULL DEFAULT false,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_attribute_data_type CHECK (data_type IN ('STRING','TEXT','NUMBER','DECIMAL','DATE','DATETIME','BOOL','ENUM','REF','JSON')),
    CONSTRAINT ck_md_attribute_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_attribute_type_code ON eaio_mdm.md_attribute (type_id, attr_code) WHERE deleted = false;
CREATE INDEX idx_md_attribute_type ON eaio_mdm.md_attribute (type_id, sort_order, id);
COMMENT ON TABLE eaio_mdm.md_attribute IS '主数据类型属性定义（动态属性的校验规则与展示配置）';
COMMENT ON COLUMN eaio_mdm.md_attribute.validation IS 'JSONB 校验规则：regex/min/max/minLength/maxLength/enumValues/refTypeCode/scale';

CREATE TABLE eaio_mdm.md_category (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    parent_id BIGINT,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    path VARCHAR(500) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_category_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_category_type_code ON eaio_mdm.md_category (type_id, code) WHERE deleted = false;
CREATE INDEX idx_md_category_parent ON eaio_mdm.md_category (type_id, parent_id);
CREATE INDEX idx_md_category_path ON eaio_mdm.md_category (type_id, path);
COMMENT ON TABLE eaio_mdm.md_category IS '主数据类型内分类树（path 为 /id1/id2/.../，深度 ≤ 8）';

CREATE TABLE eaio_mdm.md_code_rule (
    id BIGINT PRIMARY KEY,
    type_id BIGINT NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    pattern VARCHAR(64) NOT NULL,
    prefix VARCHAR(32),
    date_format VARCHAR(16),
    seq_length INT NOT NULL,
    seq_start BIGINT NOT NULL DEFAULT 1,
    seq_step INT NOT NULL DEFAULT 1,
    allow_manual BOOLEAN NOT NULL DEFAULT false,
    status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
    version INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_md_code_rule_seq_length CHECK (seq_length BETWEEN 1 AND 12),
    CONSTRAINT ck_md_code_rule_seq_step CHECK (seq_step > 0),
    CONSTRAINT ck_md_code_rule_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_md_code_rule_type ON eaio_mdm.md_code_rule (type_id) WHERE deleted = false;
COMMENT ON TABLE eaio_mdm.md_code_rule IS '编码规则：每个类型至多一条未删除规则；pattern 含 {PREFIX}/{YYYY...}/{SEQ:n}';
COMMENT ON COLUMN eaio_mdm.md_code_rule.date_format IS '序列周期：YYYY/YYYYMM/YYYYMMDD/NONE（由 pattern 日期片段推导）';

CREATE TABLE eaio_mdm.md_code_sequence (
    id BIGINT PRIMARY KEY,
    rule_id BIGINT NOT NULL,
    period_key VARCHAR(16) NOT NULL,
    current_value BIGINT NOT NULL,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_code_sequence_rule_period ON eaio_mdm.md_code_sequence (rule_id, period_key);
COMMENT ON TABLE eaio_mdm.md_code_sequence IS '编码序列（派生表）：按规则+周期原子自增，行锁提供集群级互斥';
COMMENT ON COLUMN eaio_mdm.md_code_sequence.period_key IS '周期键：YYYY/YYYYMM/YYYYMMDD 或 NONE';

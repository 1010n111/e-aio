CREATE TABLE eaio_approval.approval_rule (
  id BIGINT NOT NULL,
  rule_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  biz_type VARCHAR(64) NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  priority INT NOT NULL DEFAULT 100,
  condition_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  target_def_key VARCHAR(64) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  description VARCHAR(512),
  effective_from TIMESTAMPTZ,
  effective_to TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_approval_rule PRIMARY KEY (id),
  CONSTRAINT ck_approval_rule_org CHECK (org_id >= 0),
  CONSTRAINT ck_approval_rule_priority CHECK (priority >= 0),
  CONSTRAINT ck_approval_rule_effective CHECK (effective_from IS NULL OR effective_to IS NULL OR effective_from <= effective_to)
);
CREATE UNIQUE INDEX uk_approval_rule_code ON eaio_approval.approval_rule (rule_code) WHERE deleted = FALSE;
CREATE INDEX idx_approval_rule_biz ON eaio_approval.approval_rule (biz_type, org_id, priority) WHERE deleted = FALSE AND enabled = TRUE;
CREATE INDEX idx_approval_rule_target ON eaio_approval.approval_rule (target_def_key);
COMMENT ON TABLE eaio_approval.approval_rule IS '分级审批规则：按 biz_type + 组织（0=全局）+ 条件（金额/职级/组织）匹配目标流程定义';
COMMENT ON COLUMN eaio_approval.approval_rule.org_id IS '规则归属组织；0 表示全局/集团默认；匹配时按组织具体度（自身>祖先>全局）排序';
COMMENT ON COLUMN eaio_approval.approval_rule.condition_json IS '结构化条件：{"all|any":[{"field","op","value"}]}，字段白名单 amount/applicantLevel/orgId';
COMMENT ON COLUMN eaio_approval.approval_rule.effective_from IS '生效开始时间（含）；NULL 表示立即生效';
COMMENT ON COLUMN eaio_approval.approval_rule.effective_to IS '生效结束时间（含）；NULL 表示长期有效';

CREATE TABLE eaio_approval.approval_record (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  task_id BIGINT,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  action VARCHAR(16) NOT NULL,
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_org_id BIGINT,
  comment VARCHAR(2000),
  attachment_ids JSONB,
  form_snapshot JSONB,
  detail JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_approval_record PRIMARY KEY (id),
  CONSTRAINT ck_approval_record_action CHECK (action IN ('SUBMIT','APPROVE','REJECT','TRANSFER','ADD_SIGN','WITHDRAW','TERMINATE','URGE'))
);
CREATE INDEX idx_approval_record_instance ON eaio_approval.approval_record (instance_id, created_at, id);
CREATE INDEX idx_approval_record_operator ON eaio_approval.approval_record (operator_id, created_at DESC);
COMMENT ON TABLE eaio_approval.approval_record IS '审批记录（只追加）：审批视角的提交/同意/驳回/转办/加签/撤回/终止/催办；instance_id 逻辑关联 workflow 实例';
COMMENT ON COLUMN eaio_approval.approval_record.form_snapshot IS '提交/审批时的表单数据快照（表单版本冻结）';
COMMENT ON COLUMN eaio_approval.approval_record.detail IS '扩展明细：SUBMIT 记 {ruleCode,defKey,defVersion}；TRANSFER/ADD_SIGN 记 from/to 或 userId';

CREATE TABLE eaio_workflow.process_definition (
  id BIGINT NOT NULL,
  def_key VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  category VARCHAR(16) NOT NULL DEFAULT 'GENERIC',
  def_version INT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  flowable_def_id VARCHAR(64),
  bpmn_xml TEXT NOT NULL,
  variable_schema JSONB NOT NULL DEFAULT '{}'::jsonb,
  biz_resource_code VARCHAR(64),
  description VARCHAR(512),
  published_at TIMESTAMPTZ,
  published_by BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_definition PRIMARY KEY (id),
  CONSTRAINT ck_process_definition_category CHECK (category IN ('GENERIC','APPROVAL')),
  CONSTRAINT ck_process_definition_status CHECK (status IN ('DRAFT','PUBLISHED','SUSPENDED','ARCHIVED'))
);
CREATE UNIQUE INDEX uk_process_definition_key_version ON eaio_workflow.process_definition (def_key, def_version) WHERE deleted = FALSE;
CREATE INDEX idx_process_definition_key_status ON eaio_workflow.process_definition (def_key, status);
COMMENT ON TABLE eaio_workflow.process_definition IS '流程定义版本：草稿可改、发布不可变；bpmn_xml 为含 eaio 扩展与结构化条件的原文';
COMMENT ON COLUMN eaio_workflow.process_definition.biz_resource_code IS '业务资源码（如 finance:payment），跨组织审批授权 access_grant.resource_code 用';
COMMENT ON COLUMN eaio_workflow.process_definition.variable_schema IS '流程变量 JSON Schema：发布时校验条件字段与类型';
COMMENT ON COLUMN eaio_workflow.process_definition.flowable_def_id IS 'Flowable 部署后的 processDefinitionId（发布时写入）';

CREATE TABLE eaio_workflow.process_node (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  node_type VARCHAR(24) NOT NULL,
  parent_node_key VARCHAR(64),
  assignee_type VARCHAR(24),
  assignee_config JSONB,
  multi_instance_mode VARCHAR(8) NOT NULL DEFAULT 'NONE',
  form_template_id BIGINT,
  timeout_seconds INT,
  timeout_action VARCHAR(16),
  remind_interval_seconds INT,
  sod_permission_code VARCHAR(128),
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_node PRIMARY KEY (id),
  CONSTRAINT fk_process_node_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id),
  CONSTRAINT uk_process_node_definition_node UNIQUE (definition_id, node_key),
  CONSTRAINT ck_process_node_type CHECK (node_type IN ('START','USER_TASK','EXCLUSIVE_GATEWAY','PARALLEL_GATEWAY','SUB_PROCESS','END')),
  CONSTRAINT ck_process_node_mi CHECK (multi_instance_mode IN ('NONE','ALL','ANY')),
  CONSTRAINT ck_process_node_timeout_action CHECK (timeout_action IS NULL OR timeout_action IN ('REMIND','ESCALATE')),
  CONSTRAINT ck_process_node_timeout_seconds CHECK (timeout_seconds IS NULL OR timeout_seconds >= 60),
  CONSTRAINT ck_process_node_remind CHECK (remind_interval_seconds IS NULL OR remind_interval_seconds >= 60)
);
CREATE INDEX idx_process_node_definition ON eaio_workflow.process_node (definition_id, sort_order);
COMMENT ON TABLE eaio_workflow.process_node IS '定义投影（派生表）：发布时重建，无统一列';
COMMENT ON COLUMN eaio_workflow.process_node.parent_node_key IS '嵌入式子流程内节点指向子流程节点 key';
COMMENT ON COLUMN eaio_workflow.process_node.multi_instance_mode IS 'NONE=单任务/默认；ALL=会签；ANY=或签（本地任务层实现）';

CREATE TABLE eaio_workflow.process_condition (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  source_node_key VARCHAR(64) NOT NULL,
  target_node_key VARCHAR(64) NOT NULL,
  condition_json JSONB NOT NULL,
  expr_text VARCHAR(256) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_condition PRIMARY KEY (id),
  CONSTRAINT fk_process_condition_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id)
);
CREATE INDEX idx_process_condition_definition ON eaio_workflow.process_condition (definition_id, source_node_key, sort_order);
COMMENT ON TABLE eaio_workflow.process_condition IS '定义投影（派生表）：排他网关出边结构化条件 + 生成的等值表达式';
COMMENT ON COLUMN eaio_workflow.process_condition.condition_json IS '结构化条件：{"all|any":[{"field","op","value"}]}；默认边为 {"default":true}';
COMMENT ON COLUMN eaio_workflow.process_condition.expr_text IS '生成给 Flowable 的 JUEL 等值表达式：__cond_<gwKey> == <targetKey>';

CREATE TABLE eaio_workflow.process_instance (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  def_key VARCHAR(64) NOT NULL,
  def_version INT NOT NULL,
  flowable_instance_id VARCHAR(64) NOT NULL,
  biz_type VARCHAR(64) NOT NULL,
  biz_id VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary JSONB,
  biz_url VARCHAR(512),
  source VARCHAR(16) NOT NULL DEFAULT 'DIRECT',
  initiator_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'RUNNING',
  result VARCHAR(16),
  current_node_key VARCHAR(64),
  current_node_name VARCHAR(128),
  started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  ended_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_instance PRIMARY KEY (id),
  CONSTRAINT ck_process_instance_source CHECK (source IN ('APPROVAL','DIRECT')),
  CONSTRAINT ck_process_instance_status CHECK (status IN ('RUNNING','SUSPENDED','COMPLETED','TERMINATED','WITHDRAWN')),
  CONSTRAINT ck_process_instance_result CHECK (
    (status = 'COMPLETED' AND result = 'APPROVED')
    OR (status = 'TERMINATED' AND (result IS NULL OR result = 'REJECTED'))
    OR (status IN ('RUNNING','SUSPENDED','WITHDRAWN') AND result IS NULL)
  ),
  CONSTRAINT ck_process_instance_ended CHECK ((status IN ('COMPLETED','TERMINATED','WITHDRAWN')) = (ended_at IS NOT NULL))
);
CREATE UNIQUE INDEX uk_process_instance_active_biz ON eaio_workflow.process_instance (biz_type, biz_id)
  WHERE status IN ('RUNNING','SUSPENDED') AND deleted = FALSE;
CREATE INDEX idx_process_instance_biz ON eaio_workflow.process_instance (biz_type, biz_id);
CREATE INDEX idx_process_instance_initiator ON eaio_workflow.process_instance (source, initiator_id, started_at DESC);
CREATE INDEX idx_process_instance_org ON eaio_workflow.process_instance (source, org_id, started_at DESC);
CREATE INDEX idx_process_instance_started ON eaio_workflow.process_instance (started_at);
COMMENT ON TABLE eaio_workflow.process_instance IS '流程实例：与业务单据 (biz_type,biz_id) 绑定；同一单据同时只允许一个活动实例';
COMMENT ON COLUMN eaio_workflow.process_instance.source IS 'APPROVAL=审批中心发起（产生审批记录与 ApprovalCompletedEvent）；DIRECT=业务直连通用流程';
COMMENT ON COLUMN eaio_workflow.process_instance.result IS 'COMPLETED 必为 APPROVED；TERMINATED 可空（管理员终止）或 REJECTED（驳回）';

CREATE TABLE eaio_workflow.process_task (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  flowable_task_id VARCHAR(64) NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  node_name VARCHAR(128) NOT NULL,
  assignee_id BIGINT NOT NULL,
  assignee_org_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  action VARCHAR(16),
  due_at TIMESTAMPTZ,
  remind_count INT NOT NULL DEFAULT 0,
  last_reminded_at TIMESTAMPTZ,
  escalation_level INT NOT NULL DEFAULT 0,
  completed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_process_task PRIMARY KEY (id),
  CONSTRAINT fk_process_task_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id),
  CONSTRAINT ck_process_task_status CHECK (status IN ('PENDING','COMPLETED','CANCELLED')),
  CONSTRAINT ck_process_task_action CHECK (action IS NULL OR action IN ('APPROVE','REJECT','CANCEL'))
);
CREATE UNIQUE INDEX uk_process_task_pending_assignee ON eaio_workflow.process_task (instance_id, node_key, assignee_id)
  WHERE status = 'PENDING' AND deleted = FALSE;
CREATE INDEX idx_process_task_pending_assignee ON eaio_workflow.process_task (assignee_id, status, created_at DESC);
CREATE INDEX idx_process_task_instance ON eaio_workflow.process_task (instance_id, node_key);
CREATE INDEX idx_process_task_due ON eaio_workflow.process_task (due_at) WHERE status = 'PENDING' AND due_at IS NOT NULL AND deleted = FALSE;
COMMENT ON TABLE eaio_workflow.process_task IS '任务：会签/或签为同一 flowable_task_id 下的多条本地任务；同节点同办理人仅一条 PENDING';
COMMENT ON COLUMN eaio_workflow.process_task.flowable_task_id IS '共享的 Flowable 用户任务 ID（Flowable 侧始终单任务）';
COMMENT ON COLUMN eaio_workflow.process_task.action IS '完成动作：APPROVE/REJECT；CANCEL 为被或签抢单/实例终止取消';

CREATE TABLE eaio_workflow.process_action (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  task_id BIGINT,
  action VARCHAR(16) NOT NULL,
  node_key VARCHAR(64),
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_org_id BIGINT,
  comment VARCHAR(1000),
  detail JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_action PRIMARY KEY (id),
  CONSTRAINT fk_process_action_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id),
  CONSTRAINT ck_process_action_action CHECK (action IN ('START','APPROVE','REJECT','TRANSFER','ADD_SIGN','WITHDRAW','TERMINATE','SUSPEND','RESUME','URGE','REMIND','ESCALATE','COMPLETE'))
);
CREATE INDEX idx_process_action_instance ON eaio_workflow.process_action (instance_id, created_at, id);
COMMENT ON TABLE eaio_workflow.process_action IS '实例动作流水（只追加，无统一列）；operator_id=0 表示系统动作（REMIND/ESCALATE）';

CREATE TABLE eaio_workflow.form_template (
  id BIGINT NOT NULL,
  form_key VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  form_version INT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  schema_json JSONB NOT NULL,
  ui_schema_json JSONB,
  description VARCHAR(512),
  published_at TIMESTAMPTZ,
  published_by BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_form_template PRIMARY KEY (id),
  CONSTRAINT ck_form_template_status CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED'))
);
CREATE UNIQUE INDEX uk_form_template_key_version ON eaio_workflow.form_template (form_key, form_version) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_workflow.form_template IS '动态表单模板版本：JSON Schema 白名单子集 + uiSchema；发布不可变';

CREATE TABLE eaio_workflow.form_data (
  id BIGINT NOT NULL,
  instance_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  form_template_id BIGINT NOT NULL,
  form_version INT NOT NULL,
  data_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_form_data PRIMARY KEY (id),
  CONSTRAINT fk_form_data_instance FOREIGN KEY (instance_id) REFERENCES eaio_workflow.process_instance (id)
);
CREATE UNIQUE INDEX uk_form_data_instance_node ON eaio_workflow.form_data (instance_id, node_key) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_workflow.form_data IS '实例表单数据：同 (instance_id,node_key) upsert 最近一次；历史快照在 approval_record.form_snapshot';

CREATE TABLE eaio_workflow.process_form_binding (
  id BIGINT NOT NULL,
  definition_id BIGINT NOT NULL,
  node_key VARCHAR(64) NOT NULL,
  form_template_id BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_process_form_binding PRIMARY KEY (id),
  CONSTRAINT fk_process_form_binding_definition FOREIGN KEY (definition_id) REFERENCES eaio_workflow.process_definition (id),
  CONSTRAINT uk_process_form_binding_def_node UNIQUE (definition_id, node_key)
);
COMMENT ON TABLE eaio_workflow.process_form_binding IS '定义投影（派生表）：节点（含 START）→ 表单模板版本快照，发布时解析并冻结';

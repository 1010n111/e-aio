CREATE TABLE eaio_portal.quick_entry (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  icon VARCHAR(64),
  route VARCHAR(256) NOT NULL,
  permission VARCHAR(128),
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_quick_entry PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_quick_entry_user_route ON eaio_portal.quick_entry (user_id, route) WHERE deleted = FALSE;
CREATE INDEX idx_quick_entry_user_sort ON eaio_portal.quick_entry (user_id, sort_order);
COMMENT ON TABLE eaio_portal.quick_entry IS '用户快捷入口（≤12 个；route 仅站内路径）';
COMMENT ON COLUMN eaio_portal.quick_entry.permission IS '目标路由所需权限码，可空；保存时经 PermissionApi.check 校验';

CREATE TABLE eaio_portal.preference (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  pref_key VARCHAR(64) NOT NULL,
  pref_value JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_preference PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_preference_user_key ON eaio_portal.preference (user_id, pref_key) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_portal.preference IS '用户偏好（theme/language/sidebarCollapsed/messagePageSize/messagePollSeconds/notifyChannels）';

CREATE TABLE eaio_portal.message (
  id BIGINT NOT NULL,
  category VARCHAR(32) NOT NULL DEFAULT 'SYSTEM',
  title VARCHAR(256) NOT NULL,
  content VARCHAR(4096) NOT NULL,
  sender_id BIGINT NOT NULL DEFAULT 0,
  sender_name VARCHAR(64),
  biz_type VARCHAR(64),
  biz_id BIGINT,
  link VARCHAR(512),
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  source_event_id VARCHAR(64),
  idempotency_key VARCHAR(128),
  published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expire_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_message PRIMARY KEY (id),
  CONSTRAINT ck_message_category CHECK (category IN ('SYSTEM','APPROVAL','TODO','NOTICE','OA','SECURITY')),
  CONSTRAINT ck_message_priority CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT'))
);
CREATE UNIQUE INDEX uk_message_idempotency ON eaio_portal.message (idempotency_key) WHERE idempotency_key IS NOT NULL AND deleted = FALSE;
CREATE INDEX idx_message_category_published ON eaio_portal.message (category, published_at DESC);
COMMENT ON TABLE eaio_portal.message IS '系统通知消息（sender_id=0 为系统；与 oa chat_message 区分）';

CREATE TABLE eaio_portal.message_recipient (
  id BIGINT NOT NULL,
  message_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  read BOOLEAN NOT NULL DEFAULT FALSE,
  read_at TIMESTAMPTZ,
  mentioned BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_message_recipient PRIMARY KEY (id),
  CONSTRAINT fk_message_recipient_message FOREIGN KEY (message_id) REFERENCES eaio_portal.message (id)
);
CREATE UNIQUE INDEX uk_message_recipient_msg_user ON eaio_portal.message_recipient (message_id, user_id);
CREATE INDEX idx_message_recipient_user_read ON eaio_portal.message_recipient (user_id, read, message_id);
COMMENT ON TABLE eaio_portal.message_recipient IS '消息收件人与读态（read 单调 false→true；mentioned 为 @提醒标记）';

CREATE TABLE eaio_portal.notify_task (
  id BIGINT NOT NULL,
  channel VARCHAR(16) NOT NULL,
  template_code VARCHAR(64),
  title VARCHAR(256) NOT NULL,
  content VARCHAR(4096) NOT NULL,
  receiver_user_id BIGINT,
  receiver_address VARCHAR(256),
  params_json JSONB NOT NULL DEFAULT '{}'::jsonb,
  biz_type VARCHAR(64),
  biz_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  max_attempts INT NOT NULL DEFAULT 3,
  next_retry_at TIMESTAMPTZ,
  sent_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  idempotency_key VARCHAR(128) NOT NULL,
  source_event_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_notify_task PRIMARY KEY (id),
  CONSTRAINT ck_notify_task_channel CHECK (channel IN ('EMAIL','SMS','WECOM','DINGTALK')),
  CONSTRAINT ck_notify_task_status CHECK (status IN ('PENDING','SENDING','SENT','FAILED','SKIPPED'))
);
CREATE UNIQUE INDEX uk_notify_task_idempotency ON eaio_portal.notify_task (idempotency_key);
CREATE INDEX idx_notify_task_status_retry ON eaio_portal.notify_task (status, next_retry_at);
COMMENT ON TABLE eaio_portal.notify_task IS '异步通知任务（SITE 不走此表；渠道凭据走环境变量，不落库）';
COMMENT ON COLUMN eaio_portal.notify_task.receiver_address IS '收件地址（邮箱/手机号/webhook），接口展示脱敏';

CREATE TABLE eaio_portal.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(128) NOT NULL DEFAULT '',
  consumed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_portal.event_consume_record (event_id, consumer, coalesce(business_id, ''));
COMMENT ON TABLE eaio_portal.event_consume_record IS '事件消费幂等记录（OrgLifecycleChangedEvent 等）';

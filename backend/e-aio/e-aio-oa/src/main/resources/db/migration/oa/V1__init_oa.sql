CREATE TABLE eaio_oa.todo (
  id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  source_type VARCHAR(32) NOT NULL,
  source_id VARCHAR(128) NOT NULL,
  title VARCHAR(256) NOT NULL,
  content VARCHAR(1024),
  link VARCHAR(512),
  biz_type VARCHAR(64),
  biz_id BIGINT,
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  due_at TIMESTAMPTZ,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  completed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_todo PRIMARY KEY (id),
  CONSTRAINT ck_todo_source_type CHECK (source_type IN ('SCHEDULE','MEETING','DOC','KNOWLEDGE','PORTAL_HANDOVER','EXTERNAL')),
  CONSTRAINT ck_todo_priority CHECK (priority IN ('LOW','NORMAL','HIGH','URGENT')),
  CONSTRAINT ck_todo_status CHECK (status IN ('PENDING','DONE','CANCELLED'))
);
CREATE UNIQUE INDEX uk_todo_source_user ON eaio_oa.todo (user_id, source_type, source_id) WHERE deleted = FALSE;
CREATE INDEX idx_todo_user_status ON eaio_oa.todo (user_id, status, due_at);
CREATE INDEX idx_todo_user_source ON eaio_oa.todo (user_id, source_type, status);
COMMENT ON TABLE eaio_oa.todo IS '自有待办（不含审批待办，审批待办实时经 ApprovalApi 聚合）';
COMMENT ON COLUMN eaio_oa.todo.source_type IS 'SCHEDULE 日程提醒 / MEETING 会议邀请 / DOC 文档 / KNOWLEDGE 知识库 / PORTAL_HANDOVER 交接待办 / EXTERNAL 外部系统';

CREATE TABLE eaio_oa.schedule (
  id BIGINT NOT NULL,
  owner_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(256) NOT NULL,
  description VARCHAR(2048),
  start_time TIMESTAMPTZ NOT NULL,
  end_time TIMESTAMPTZ NOT NULL,
  all_day BOOLEAN NOT NULL DEFAULT FALSE,
  location VARCHAR(256),
  visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
  source_type VARCHAR(16) NOT NULL DEFAULT 'MANUAL',
  source_id BIGINT,
  reminder_minutes INT,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_schedule PRIMARY KEY (id),
  CONSTRAINT ck_schedule_visibility CHECK (visibility IN ('PRIVATE','TEAM','ORG')),
  CONSTRAINT ck_schedule_source_type CHECK (source_type IN ('MANUAL','MEETING','SYSTEM')),
  CONSTRAINT ck_schedule_status CHECK (status IN ('ACTIVE','CANCELLED')),
  CONSTRAINT ck_schedule_time CHECK (end_time > start_time),
  CONSTRAINT ck_schedule_reminder CHECK (reminder_minutes IS NULL OR (reminder_minutes >= 0 AND reminder_minutes <= 10080))
);
CREATE INDEX idx_schedule_owner_time ON eaio_oa.schedule (owner_id, start_time, end_time);
CREATE INDEX idx_schedule_org_time ON eaio_oa.schedule (org_id, visibility, start_time);
COMMENT ON TABLE eaio_oa.schedule IS '日程（含会议联动生成的日程，source_type=MEETING 时 source_id 为 meeting_booking.id）';
COMMENT ON COLUMN eaio_oa.schedule.org_id IS '创建人主组织冗余，用于 TEAM/ORG 可见性过滤';

CREATE TABLE eaio_oa.schedule_participant (
  id BIGINT NOT NULL,
  schedule_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  response VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_schedule_participant PRIMARY KEY (id),
  CONSTRAINT ck_schedule_participant_response CHECK (response IN ('PENDING','ACCEPTED','DECLINED','TENTATIVE')),
  CONSTRAINT fk_schedule_participant_schedule FOREIGN KEY (schedule_id) REFERENCES eaio_oa.schedule (id)
);
CREATE UNIQUE INDEX uk_schedule_participant_schedule_user ON eaio_oa.schedule_participant (schedule_id, user_id) WHERE deleted = FALSE;
CREATE INDEX idx_schedule_participant_user ON eaio_oa.schedule_participant (user_id);
COMMENT ON TABLE eaio_oa.schedule_participant IS '日程参与者与响应（会议参与者由 meeting_booking.attendee_ids 同步写入）';

CREATE TABLE eaio_oa.meeting_room (
  id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  capacity INT,
  location VARCHAR(256),
  equipment VARCHAR(512),
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_room PRIMARY KEY (id),
  CONSTRAINT ck_meeting_room_status CHECK (status IN ('ENABLED','DISABLED'))
);
CREATE UNIQUE INDEX uk_meeting_room_code ON eaio_oa.meeting_room (code) WHERE deleted = FALSE;
CREATE INDEX idx_meeting_room_org ON eaio_oa.meeting_room (org_id, status);
COMMENT ON TABLE eaio_oa.meeting_room IS '会议室（org_id=0 为公共会议室）';

CREATE TABLE eaio_oa.meeting_booking (
  id BIGINT NOT NULL,
  room_id BIGINT NOT NULL,
  title VARCHAR(256) NOT NULL,
  organizer_id BIGINT NOT NULL,
  start_time TIMESTAMPTZ NOT NULL,
  end_time TIMESTAMPTZ NOT NULL,
  attendee_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
  remark VARCHAR(1024),
  status VARCHAR(16) NOT NULL DEFAULT 'BOOKED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_booking PRIMARY KEY (id),
  CONSTRAINT ck_meeting_booking_status CHECK (status IN ('BOOKED','CANCELLED','FINISHED')),
  CONSTRAINT ck_meeting_booking_time CHECK (end_time > start_time),
  CONSTRAINT fk_meeting_booking_room FOREIGN KEY (room_id) REFERENCES eaio_oa.meeting_room (id)
);
CREATE INDEX idx_meeting_booking_room_time ON eaio_oa.meeting_booking (room_id, status, start_time, end_time);
CREATE INDEX idx_meeting_booking_organizer ON eaio_oa.meeting_booking (organizer_id, start_time);
CREATE INDEX idx_meeting_booking_attendees ON eaio_oa.meeting_booking USING GIN (attendee_ids jsonb_path_ops);
COMMENT ON TABLE eaio_oa.meeting_booking IS '会议室预定（冲突由 Redis 锁 + 事务内查询保证，无数据库排他约束）';
COMMENT ON COLUMN eaio_oa.meeting_booking.attendee_ids IS '参与者 userId 数组（去重、≤200）';

CREATE TABLE eaio_oa.meeting_minutes (
  id BIGINT NOT NULL,
  booking_id BIGINT NOT NULL,
  content TEXT NOT NULL DEFAULT '',
  action_items JSONB NOT NULL DEFAULT '[]'::jsonb,
  author_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_meeting_minutes PRIMARY KEY (id),
  CONSTRAINT ck_meeting_minutes_status CHECK (status IN ('DRAFT','PUBLISHED')),
  CONSTRAINT fk_meeting_minutes_booking FOREIGN KEY (booking_id) REFERENCES eaio_oa.meeting_booking (id)
);
CREATE UNIQUE INDEX uk_meeting_minutes_booking ON eaio_oa.meeting_minutes (booking_id) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_oa.meeting_minutes IS '会议纪要（1:1 预定；发布后不可改）';
COMMENT ON COLUMN eaio_oa.meeting_minutes.action_items IS '行动项数组 [{content, assigneeId, dueDate}]，P1 仅展示';

CREATE TABLE eaio_oa.doc (
  id BIGINT NOT NULL,
  name VARCHAR(256) NOT NULL,
  folder_id BIGINT NOT NULL DEFAULT 0,
  owner_id BIGINT NOT NULL,
  org_id BIGINT NOT NULL DEFAULT 0,
  file_id BIGINT,
  current_version_id BIGINT,
  visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
  summary VARCHAR(1024),
  tags JSONB NOT NULL DEFAULT '[]'::jsonb,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc PRIMARY KEY (id),
  CONSTRAINT ck_doc_visibility CHECK (visibility IN ('PRIVATE','ORG','SHARED')),
  CONSTRAINT ck_doc_status CHECK (status IN ('ACTIVE','ARCHIVED','DELETED'))
);
CREATE INDEX idx_doc_owner ON eaio_oa.doc (owner_id, status);
CREATE INDEX idx_doc_org ON eaio_oa.doc (org_id, visibility, status);
CREATE UNIQUE INDEX uk_doc_owner_name ON eaio_oa.doc (owner_id, name) WHERE deleted = FALSE AND status <> 'DELETED';
COMMENT ON TABLE eaio_oa.doc IS '文档元数据（文件字节存 platform FileApi，bizType=oa:doc）';
COMMENT ON COLUMN eaio_oa.doc.folder_id IS 'P1 固定 0（无文件夹树，登记 7.6）';
COMMENT ON COLUMN eaio_oa.doc.file_id IS '当前版本 file_id 冗余';

CREATE TABLE eaio_oa.doc_version (
  id BIGINT NOT NULL,
  doc_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  file_id BIGINT NOT NULL,
  size BIGINT NOT NULL DEFAULT 0,
  checksum VARCHAR(64),
  comment VARCHAR(512),
  uploaded_by BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc_version PRIMARY KEY (id),
  CONSTRAINT fk_doc_version_doc FOREIGN KEY (doc_id) REFERENCES eaio_oa.doc (id)
);
CREATE UNIQUE INDEX uk_doc_version_doc_no ON eaio_oa.doc_version (doc_id, version_no) WHERE deleted = FALSE;
COMMENT ON TABLE eaio_oa.doc_version IS '文档版本（只追加；恢复版本创建新版本，不删历史）';

CREATE TABLE eaio_oa.doc_permission (
  id BIGINT NOT NULL,
  doc_id BIGINT NOT NULL,
  subject_type VARCHAR(16) NOT NULL,
  subject_id BIGINT NOT NULL,
  permission VARCHAR(16) NOT NULL,
  granted_by BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_doc_permission PRIMARY KEY (id),
  CONSTRAINT ck_doc_permission_subject CHECK (subject_type IN ('USER','ORG','ROLE')),
  CONSTRAINT ck_doc_permission_level CHECK (permission IN ('READ','WRITE','MANAGE')),
  CONSTRAINT fk_doc_permission_doc FOREIGN KEY (doc_id) REFERENCES eaio_oa.doc (id)
);
CREATE UNIQUE INDEX uk_doc_permission_subject ON eaio_oa.doc_permission (doc_id, subject_type, subject_id, permission) WHERE deleted = FALSE;
CREATE INDEX idx_doc_permission_subject ON eaio_oa.doc_permission (subject_type, subject_id);
COMMENT ON TABLE eaio_oa.doc_permission IS '文档授权（USER/ORG 生效，ROLE P1 仅存不判定，登记 7.6）';

CREATE TABLE eaio_oa.kb (
  id BIGINT NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(1024),
  org_id BIGINT NOT NULL DEFAULT 0,
  owner_id BIGINT NOT NULL,
  visibility VARCHAR(16) NOT NULL DEFAULT 'ORG',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb PRIMARY KEY (id),
  CONSTRAINT ck_kb_visibility CHECK (visibility IN ('PRIVATE','ORG','PUBLIC')),
  CONSTRAINT ck_kb_status CHECK (status IN ('ACTIVE','DISABLED'))
);
CREATE INDEX idx_kb_org ON eaio_oa.kb (org_id, visibility, status);
COMMENT ON TABLE eaio_oa.kb IS '知识库容器（P1 无库级授权表，PRIVATE 仅 owner）';

CREATE TABLE eaio_oa.kb_category (
  id BIGINT NOT NULL,
  kb_id BIGINT NOT NULL,
  parent_id BIGINT NOT NULL DEFAULT 0,
  name VARCHAR(128) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  path VARCHAR(512) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb_category PRIMARY KEY (id),
  CONSTRAINT fk_kb_category_kb FOREIGN KEY (kb_id) REFERENCES eaio_oa.kb (id)
);
CREATE UNIQUE INDEX uk_kb_category_name ON eaio_oa.kb_category (kb_id, parent_id, name) WHERE deleted = FALSE;
CREATE INDEX idx_kb_category_path ON eaio_oa.kb_category (kb_id, path);
COMMENT ON TABLE eaio_oa.kb_category IS '知识库分类树（path 物化路径 /{parentPath}/{id}）';

CREATE TABLE eaio_oa.kb_article (
  id BIGINT NOT NULL,
  kb_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(256) NOT NULL,
  content TEXT NOT NULL DEFAULT '',
  content_format VARCHAR(16) NOT NULL DEFAULT 'MARKDOWN',
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  author_id BIGINT NOT NULL,
  published_at TIMESTAMPTZ,
  view_count BIGINT NOT NULL DEFAULT 0,
  tags JSONB NOT NULL DEFAULT '[]'::jsonb,
  search_indexed BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_kb_article PRIMARY KEY (id),
  CONSTRAINT ck_kb_article_format CHECK (content_format IN ('MARKDOWN','TEXT')),
  CONSTRAINT ck_kb_article_status CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED')),
  CONSTRAINT fk_kb_article_kb FOREIGN KEY (kb_id) REFERENCES eaio_oa.kb (id)
);
CREATE INDEX idx_kb_article_kb_status ON eaio_oa.kb_article (kb_id, status, published_at DESC);
CREATE INDEX idx_kb_article_category ON eaio_oa.kb_article (category_id, status);
COMMENT ON TABLE eaio_oa.kb_article IS '知识库文章（search_indexed 预留给 OpenSearch 索引）';

CREATE TABLE eaio_oa.chat_conversation (
  id BIGINT NOT NULL,
  type VARCHAR(16) NOT NULL,
  single_key VARCHAR(64),
  name VARCHAR(128),
  owner_id BIGINT NOT NULL DEFAULT 0,
  org_id BIGINT NOT NULL DEFAULT 0,
  last_message_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_chat_conversation PRIMARY KEY (id),
  CONSTRAINT ck_chat_conversation_type CHECK (type IN ('SINGLE','GROUP'))
);
CREATE UNIQUE INDEX uk_chat_conversation_single_key ON eaio_oa.chat_conversation (single_key) WHERE type = 'SINGLE' AND deleted = FALSE;
CREATE INDEX idx_chat_conversation_last ON eaio_oa.chat_conversation (last_message_at DESC NULLS LAST);
COMMENT ON TABLE eaio_oa.chat_conversation IS 'IM 会话（SINGLE 单聊按 single_key=min:max 唯一；GROUP 群聊）';
COMMENT ON COLUMN eaio_oa.chat_conversation.single_key IS '单聊唯一键 min(userA,userB):max(userA,userB)';

CREATE TABLE eaio_oa.chat_member (
  id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  role VARCHAR(16) NOT NULL DEFAULT 'MEMBER',
  last_read_at TIMESTAMPTZ,
  joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by BIGINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_chat_member PRIMARY KEY (id),
  CONSTRAINT ck_chat_member_role CHECK (role IN ('OWNER','MEMBER')),
  CONSTRAINT fk_chat_member_conversation FOREIGN KEY (conversation_id) REFERENCES eaio_oa.chat_conversation (id)
);
CREATE UNIQUE INDEX uk_chat_member_conv_user ON eaio_oa.chat_member (conversation_id, user_id) WHERE deleted = FALSE;
CREATE INDEX idx_chat_member_user ON eaio_oa.chat_member (user_id);
COMMENT ON TABLE eaio_oa.chat_member IS '会话成员（未读=last_read_at 之后他人消息数）';

CREATE TABLE eaio_oa.chat_message (
  id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  sender_id BIGINT NOT NULL,
  content TEXT NOT NULL,
  content_type VARCHAR(16) NOT NULL DEFAULT 'TEXT',
  client_msg_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT pk_chat_message PRIMARY KEY (id),
  CONSTRAINT ck_chat_message_content_type CHECK (content_type IN ('TEXT')),
  CONSTRAINT fk_chat_message_conversation FOREIGN KEY (conversation_id) REFERENCES eaio_oa.chat_conversation (id)
);
CREATE INDEX idx_chat_message_conv_time ON eaio_oa.chat_message (conversation_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX uk_chat_message_client ON eaio_oa.chat_message (sender_id, client_msg_id) WHERE client_msg_id IS NOT NULL;
COMMENT ON TABLE eaio_oa.chat_message IS '聊天消息（只追加；P1 仅文本，文件消息延后）';

CREATE TABLE eaio_oa.event_outbox (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  aggregate_type VARCHAR(64) NOT NULL,
  aggregate_id BIGINT NOT NULL,
  payload_json JSONB NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  next_retry_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  occurred_at TIMESTAMPTZ NOT NULL,
  delivered_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_outbox PRIMARY KEY (id),
  CONSTRAINT ck_event_outbox_status CHECK (status IN ('PENDING','PUBLISHED','DEAD'))
);
CREATE UNIQUE INDEX uk_event_outbox_event ON eaio_oa.event_outbox (event_id);
CREATE INDEX idx_event_outbox_status ON eaio_oa.event_outbox (status, next_retry_at);
COMMENT ON TABLE eaio_oa.event_outbox IS '发件箱（同 P1-6 结构；DocUploadedEvent 经此投递）';

CREATE TABLE eaio_oa.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(128) NOT NULL DEFAULT '',
  consumed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_oa.event_consume_record (event_id, consumer, coalesce(business_id, ''));
COMMENT ON TABLE eaio_oa.event_consume_record IS '消费幂等记录（P1 无消费方，预留）';

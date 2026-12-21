CREATE TABLE eaio_workflow.event_outbox (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  aggregate_type VARCHAR(64),
  aggregate_id VARCHAR(64),
  payload_json TEXT NOT NULL,
  org_id BIGINT,
  operator_id BIGINT,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_at TIMESTAMPTZ,
  last_error VARCHAR(512),
  awaiting_consumer BOOLEAN NOT NULL DEFAULT false,
  occurred_at TIMESTAMPTZ NOT NULL,
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_outbox PRIMARY KEY (id),
  CONSTRAINT ck_event_outbox_status CHECK (status IN ('PENDING','PUBLISHED','DEAD'))
);
CREATE UNIQUE INDEX uk_event_outbox_event_id ON eaio_workflow.event_outbox (event_id);
CREATE INDEX idx_event_outbox_status ON eaio_workflow.event_outbox (status, next_retry_at);
CREATE INDEX idx_event_outbox_aggregate ON eaio_workflow.event_outbox (aggregate_type, aggregate_id);
COMMENT ON TABLE eaio_workflow.event_outbox IS '事务性发件箱（ProcessCompletedEvent）：与状态变更同事务写入；发布器 SKIP LOCKED 批量投递，5 次退避失败进 DEAD';

CREATE TABLE eaio_workflow.event_consume_record (
  id BIGINT NOT NULL,
  event_id VARCHAR(64) NOT NULL,
  consumer VARCHAR(64) NOT NULL,
  business_id VARCHAR(64),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_event_consume_record PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_event_consume_record_dedupe ON eaio_workflow.event_consume_record (event_id, consumer, coalesce(business_id, ''));
CREATE INDEX idx_event_consume_record_created ON eaio_workflow.event_consume_record (created_at);
COMMENT ON TABLE eaio_workflow.event_consume_record IS '消费幂等记录（预留）：去重键 = 事件ID + 消费者 + 业务ID';

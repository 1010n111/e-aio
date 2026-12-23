CREATE TABLE eaio_mdm.md_outbox (
    id BIGINT PRIMARY KEY,
    event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    aggregate_type VARCHAR(32) NOT NULL,
    aggregate_id BIGINT,
    payload_json JSONB NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ,
    last_error VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL,
    delivered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_md_outbox_status CHECK (status IN ('PENDING','FAILED','DELIVERED','DEAD'))
);
CREATE UNIQUE INDEX uk_md_outbox_event_id ON eaio_mdm.md_outbox (event_id);
CREATE INDEX idx_md_outbox_pending ON eaio_mdm.md_outbox (status, next_retry_at, id);
COMMENT ON TABLE eaio_mdm.md_outbox IS '事件发件箱：业务事务内写入，中继至少一次投递；6 次失败后 DEAD';
COMMENT ON COLUMN eaio_mdm.md_outbox.event_type IS 'MasterDataChangedEvent / MasterDataTypeChangedEvent';
COMMENT ON COLUMN eaio_mdm.md_outbox.aggregate_type IS '聚合类型：MD_INSTANCE / MD_TYPE';
COMMENT ON COLUMN eaio_mdm.md_outbox.attempts IS '已失败投递次数';
COMMENT ON COLUMN eaio_mdm.md_outbox.next_retry_at IS '下次重试时间';
COMMENT ON COLUMN eaio_mdm.md_outbox.last_error IS '最近一次投递失败原因';

CREATE TABLE eaio_mdm.md_change_feed (
    id BIGINT PRIMARY KEY,
    event_id VARCHAR(128) NOT NULL,
    type_code VARCHAR(64) NOT NULL,
    instance_id BIGINT,
    code VARCHAR(64),
    operation VARCHAR(32) NOT NULL,
    org_id BIGINT,
    payload_json JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_change_feed_event ON eaio_mdm.md_change_feed (event_id);
CREATE INDEX idx_md_change_feed_time ON eaio_mdm.md_change_feed (occurred_at, id);
COMMENT ON TABLE eaio_mdm.md_change_feed IS '外部变更流（只追加）：P3 integration 按游标拉取；默认保留 90 天';
COMMENT ON COLUMN eaio_mdm.md_change_feed.payload_json IS 'MasterDataChangedEvent 完整 JSON 载荷';

CREATE TABLE eaio_mdm.md_distribution_cursor (
    id BIGINT PRIMARY KEY,
    target_code VARCHAR(64) NOT NULL,
    last_feed_id BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_md_distribution_cursor_target ON eaio_mdm.md_distribution_cursor (target_code);
COMMENT ON TABLE eaio_mdm.md_distribution_cursor IS '分发游标（按 target 单调前进）：由 MdDistributionApi.ack 更新';
COMMENT ON COLUMN eaio_mdm.md_distribution_cursor.last_feed_id IS '已确认消费到的 md_change_feed.id';

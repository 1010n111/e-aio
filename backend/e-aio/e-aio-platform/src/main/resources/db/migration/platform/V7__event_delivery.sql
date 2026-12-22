
CREATE TABLE eaio_platform.event_delivery (
    id              BIGINT       NOT NULL,
    event_id        VARCHAR(64)  NOT NULL,
    event_type      VARCHAR(128) NOT NULL,
    payload_json    JSONB        NOT NULL,
    status          VARCHAR(32)  NOT NULL DEFAULT 'RETRYING',
    attempt_count   INT          NOT NULL DEFAULT 1,
    max_attempt     INT          NOT NULL DEFAULT 5,
    next_retry_time TIMESTAMPTZ,
    last_error      TEXT,
    trace_id        VARCHAR(64),
    finish_time     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      BIGINT,
    updated_at      TIMESTAMPTZ,
    updated_by      BIGINT,
    version         INT          NOT NULL DEFAULT 0,
    CONSTRAINT pk_event_delivery PRIMARY KEY (id),
    CONSTRAINT ck_event_delivery_status CHECK (status IN ('RETRYING', 'DONE', 'DEAD'))
);
CREATE UNIQUE INDEX uk_event_delivery_event_id ON eaio_platform.event_delivery (event_id);
CREATE INDEX idx_event_delivery_status_retry ON eaio_platform.event_delivery (status, next_retry_time);
CREATE INDEX idx_event_delivery_type ON eaio_platform.event_delivery (event_type);
COMMENT ON TABLE eaio_platform.event_delivery IS '事件投递登记（与业务同事务写入）+ 重试 + 死信；event_id 是消费侧幂等键';
COMMENT ON COLUMN eaio_platform.event_delivery.payload_json IS '事件载荷快照（用于重投）：只放 ID 与标量，禁止放文件内容或密钥';

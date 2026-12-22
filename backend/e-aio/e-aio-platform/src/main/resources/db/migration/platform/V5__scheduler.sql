
CREATE TABLE eaio_platform.job (
    id               BIGINT       NOT NULL,
    job_code         VARCHAR(64)  NOT NULL,
    job_name         VARCHAR(128) NOT NULL,
    handler_code     VARCHAR(128) NOT NULL,
    cron             VARCHAR(64)  NOT NULL,
    params_json      JSONB,
    enabled          BOOLEAN      NOT NULL DEFAULT true,
    timeout_seconds  INT          NOT NULL DEFAULT 300,
    retry_max        INT          NOT NULL DEFAULT 3,
    backoff_seconds  INT          NOT NULL DEFAULT 30,
    allow_concurrent BOOLEAN      NOT NULL DEFAULT false,
    next_run_time    TIMESTAMPTZ,
    last_run_time    TIMESTAMPTZ,
    last_status      VARCHAR(32),
    remark           VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       BIGINT,
    updated_at       TIMESTAMPTZ,
    updated_by       BIGINT,
    version          INT          NOT NULL DEFAULT 0,
    deleted          BOOLEAN      NOT NULL DEFAULT false,
    CONSTRAINT pk_job PRIMARY KEY (id),
    CONSTRAINT ck_job_timeout CHECK (timeout_seconds > 0),
    CONSTRAINT ck_job_retry CHECK (retry_max >= 0 AND retry_max <= 10),
    CONSTRAINT ck_job_last_status CHECK (last_status IS NULL OR last_status IN ('SUCCESS', 'FAILED', 'TIMEOUT', 'SKIPPED'))
);
CREATE UNIQUE INDEX uk_job_code ON eaio_platform.job (job_code) WHERE deleted = false;
CREATE INDEX idx_job_enabled ON eaio_platform.job (enabled);
COMMENT ON COLUMN eaio_platform.job.handler_code IS '必须命中 JobHandlerRegistry（代码注册的可执行点），否则保存/启用报 20023；禁止反射调用任意 Bean 方法';
COMMENT ON COLUMN eaio_platform.job.next_run_time IS '仅供管理页展示（执行后回写）；调度决策以内存中的调度器为准，不用本列';

CREATE TABLE eaio_platform.job_run (
    id              BIGINT      NOT NULL,
    job_code        VARCHAR(64) NOT NULL,
    trigger_type    VARCHAR(32) NOT NULL DEFAULT 'CRON',
    status          VARCHAR(32) NOT NULL DEFAULT 'RUNNING',
    attempt         INT         NOT NULL DEFAULT 1,
    start_time      TIMESTAMPTZ NOT NULL DEFAULT now(),
    end_time        TIMESTAMPTZ,
    duration_ms     INT,
    next_retry_time TIMESTAMPTZ,
    node_id         VARCHAR(64),
    trace_id        VARCHAR(64),
    error_message   TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by      BIGINT,
    CONSTRAINT pk_job_run PRIMARY KEY (id),
    CONSTRAINT ck_job_run_trigger CHECK (trigger_type IN ('CRON', 'MANUAL', 'RETRY')),
    CONSTRAINT ck_job_run_status CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED', 'TIMEOUT', 'RETRYING', 'SKIPPED'))
);
CREATE INDEX idx_job_run_code_start ON eaio_platform.job_run (job_code, start_time DESC);
CREATE INDEX idx_job_run_status_start ON eaio_platform.job_run (status, start_time);
CREATE INDEX idx_job_run_retry ON eaio_platform.job_run (next_retry_time) WHERE status = 'RETRYING';
COMMENT ON COLUMN eaio_platform.job_run.error_message IS '截断到 2000 字符：错误信息可能含业务数据，不落完整堆栈';

CREATE TABLE eaio_platform.shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    CONSTRAINT pk_shedlock PRIMARY KEY (name)
);
COMMENT ON TABLE eaio_platform.shedlock IS 'ShedLock JDBC provider 约定表：列名/类型由 provider 的 SQL 决定，禁止加列改名（统一列口径的显式例外，4.1）';

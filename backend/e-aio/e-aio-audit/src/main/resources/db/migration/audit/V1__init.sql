CREATE SCHEMA IF NOT EXISTS eaio_audit;

CREATE TABLE eaio_audit.audit_event (
    id                BIGINT       NOT NULL,
    event_uid         UUID         NOT NULL,
    chain_key         VARCHAR(64)  NOT NULL DEFAULT 'GLOBAL',
    chain_seq         BIGINT       NOT NULL,
    occurred_at       TIMESTAMPTZ  NOT NULL,
    operator_id       BIGINT       NOT NULL DEFAULT 0,
    operator_name     VARCHAR(128),
    org_id            BIGINT       NOT NULL DEFAULT 0,
    module            VARCHAR(64)  NOT NULL,
    action            VARCHAR(32)  NOT NULL,
    object_type       VARCHAR(64),
    object_id         VARCHAR(64),
    summary           VARCHAR(512),
    before_value      JSONB,
    after_value       JSONB,
    result            VARCHAR(16)  NOT NULL,
    error_code        INTEGER,
    ip                VARCHAR(64),
    user_agent        VARCHAR(512),
    trace_id          VARCHAR(64),
    request_path      VARCHAR(256),
    duration_ms       INTEGER,
    idempotency_key   VARCHAR(200),
    source            VARCHAR(16)  NOT NULL DEFAULT 'ASYNC',
    prev_hash         CHAR(64)     NOT NULL,
    row_hash          CHAR(64)     NOT NULL,
    hash_algo         VARCHAR(16)  NOT NULL DEFAULT 'SHA-256',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_event PRIMARY KEY (id, occurred_at),
    CONSTRAINT ck_audit_event_result CHECK (result IN ('SUCCESS','FAILURE')),
    CONSTRAINT ck_audit_event_source CHECK (source IN ('SYNC','ASYNC','IMPORT','RETRY')),
    CONSTRAINT ck_audit_event_action CHECK (action IN (
        'LOGIN','LOGOUT','CREATE','UPDATE','DELETE','READ','EXPORT','IMPORT',
        'GRANT','REVOKE','SUBMIT','APPROVE','REJECT','ARCHIVE','VERIFY','CONFIG')),
    CONSTRAINT ck_audit_event_chain_seq CHECK (chain_seq > 0)
) PARTITION BY RANGE (occurred_at);

COMMENT ON TABLE eaio_audit.audit_event IS '系统操作审计主表（append-only，WORM + 哈希链）；按 occurred_at 按月分区';
COMMENT ON COLUMN eaio_audit.audit_event.event_uid IS '全局唯一事件标识：写入幂等与防重放基座';
COMMENT ON COLUMN eaio_audit.audit_event.chain_key IS '哈希链分链键：GLOBAL 或 ORG:<orgId>';
COMMENT ON COLUMN eaio_audit.audit_event.chain_seq IS '链内序号，由 audit_chain_seq 分配';
COMMENT ON COLUMN eaio_audit.audit_event.prev_hash IS '前一行 row_hash（小写 hex 64），链首为 64 个 0';
COMMENT ON COLUMN eaio_audit.audit_event.row_hash IS 'SHA-256(canonical_json(业务字段) || prev_hash)';
COMMENT ON COLUMN eaio_audit.audit_event.hash_algo IS '哈希算法标识，历史行按其自身算法校验';

CREATE INDEX idx_audit_event_occurred ON eaio_audit.audit_event (occurred_at DESC);
CREATE INDEX idx_audit_event_operator_time ON eaio_audit.audit_event (operator_id, occurred_at DESC);
CREATE INDEX idx_audit_event_org_time ON eaio_audit.audit_event (org_id, occurred_at DESC);
CREATE INDEX idx_audit_event_object ON eaio_audit.audit_event (object_type, object_id, occurred_at DESC)
    WHERE object_type IS NOT NULL;
CREATE INDEX idx_audit_event_trace ON eaio_audit.audit_event (trace_id) WHERE trace_id IS NOT NULL;
CREATE INDEX idx_audit_event_idem ON eaio_audit.audit_event (idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_audit_event_module_action_time ON eaio_audit.audit_event (module, action, occurred_at DESC);
CREATE INDEX idx_audit_event_seq ON eaio_audit.audit_event (chain_key, chain_seq);
CREATE UNIQUE INDEX uk_audit_event_uid ON eaio_audit.audit_event (event_uid, occurred_at);
CREATE UNIQUE INDEX uk_audit_event_seq ON eaio_audit.audit_event (chain_key, chain_seq, occurred_at);

CREATE TABLE eaio_audit.audit_login_log (
    id                BIGINT       NOT NULL,
    event_uid         UUID         NOT NULL,
    chain_key         VARCHAR(64)  NOT NULL DEFAULT 'LOGIN:GLOBAL',
    chain_seq         BIGINT       NOT NULL,
    occurred_at       TIMESTAMPTZ  NOT NULL,
    username          VARCHAR(128) NOT NULL,
    user_id           BIGINT,
    login_type        VARCHAR(32)  NOT NULL,
    result            VARCHAR(16)  NOT NULL,
    fail_reason       VARCHAR(128),
    ip                VARCHAR(64),
    device            VARCHAR(256),
    session_id        VARCHAR(64),
    trace_id          VARCHAR(64),
    user_agent        VARCHAR(512),
    prev_hash         CHAR(64)     NOT NULL,
    row_hash          CHAR(64)     NOT NULL,
    hash_algo         VARCHAR(16)  NOT NULL DEFAULT 'SHA-256',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_login_log PRIMARY KEY (id),
    CONSTRAINT ck_audit_login_log_result CHECK (result IN ('SUCCESS','FAILURE')),
    CONSTRAINT ck_audit_login_log_type CHECK (login_type IN ('PASSWORD','MFA','SSO','LDAP','REFRESH','LOGOUT')),
    CONSTRAINT ck_audit_login_log_chain_seq CHECK (chain_seq > 0)
);
COMMENT ON TABLE eaio_audit.audit_login_log IS '登录/登出/认证失败专项审计（append-only，独立哈希链 LOGIN:*）';
CREATE INDEX idx_audit_login_log_time ON eaio_audit.audit_login_log (occurred_at DESC);
CREATE INDEX idx_audit_login_log_username ON eaio_audit.audit_login_log (username, occurred_at DESC);
CREATE INDEX idx_audit_login_log_result ON eaio_audit.audit_login_log (result, occurred_at DESC) WHERE result = 'FAILURE';
CREATE INDEX idx_audit_login_log_ip ON eaio_audit.audit_login_log (ip, occurred_at DESC) WHERE ip IS NOT NULL;
CREATE INDEX idx_audit_login_log_user ON eaio_audit.audit_login_log (user_id, occurred_at DESC) WHERE user_id IS NOT NULL;
CREATE INDEX idx_audit_login_log_seq ON eaio_audit.audit_login_log (chain_key, chain_seq);
CREATE UNIQUE INDEX uk_audit_login_log_uid ON eaio_audit.audit_login_log (event_uid);
CREATE UNIQUE INDEX uk_audit_login_log_seq ON eaio_audit.audit_login_log (chain_key, chain_seq);

CREATE TABLE eaio_audit.audit_perm_change (
    id                BIGINT       NOT NULL,
    event_uid         UUID         NOT NULL,
    chain_key         VARCHAR(64)  NOT NULL DEFAULT 'PERM:GLOBAL',
    chain_seq         BIGINT       NOT NULL,
    occurred_at       TIMESTAMPTZ  NOT NULL,
    operator_id       BIGINT       NOT NULL DEFAULT 0,
    operator_name     VARCHAR(128),
    org_id            BIGINT       NOT NULL DEFAULT 0,
    target_user_id    BIGINT,
    target_role_id    BIGINT,
    target_org_id     BIGINT,
    change_type       VARCHAR(32)  NOT NULL,
    object_type       VARCHAR(64),
    object_id         VARCHAR(64),
    before_snapshot   JSONB,
    after_snapshot    JSONB,
    result            VARCHAR(16)  NOT NULL,
    error_code        INTEGER,
    summary           VARCHAR(512),
    trace_id          VARCHAR(64),
    idempotency_key   VARCHAR(200),
    source            VARCHAR(16)  NOT NULL DEFAULT 'SYNC',
    prev_hash         CHAR(64)     NOT NULL,
    row_hash          CHAR(64)     NOT NULL,
    hash_algo         VARCHAR(16)  NOT NULL DEFAULT 'SHA-256',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_perm_change PRIMARY KEY (id),
    CONSTRAINT ck_audit_perm_change_result CHECK (result IN ('SUCCESS','FAILURE')),
    CONSTRAINT ck_audit_perm_change_type CHECK (change_type IN (
        'GRANT','REVOKE','ASSIGN','UNASSIGN','ROLE_CREATE','ROLE_UPDATE','ROLE_DELETE',
        'DATA_SCOPE','SOD','ORG_SCOPE','MFA_RESET','PASSWORD_RESET')),
    CONSTRAINT ck_audit_perm_change_source CHECK (source IN ('SYNC','ASYNC','IMPORT','RETRY')),
    CONSTRAINT ck_audit_perm_change_chain_seq CHECK (chain_seq > 0)
);
COMMENT ON TABLE eaio_audit.audit_perm_change IS '权限变更专项审计（append-only，独立哈希链 PERM:*）';
CREATE INDEX idx_audit_perm_change_time ON eaio_audit.audit_perm_change (occurred_at DESC);
CREATE INDEX idx_audit_perm_change_operator ON eaio_audit.audit_perm_change (operator_id, occurred_at DESC);
CREATE INDEX idx_audit_perm_change_target_user ON eaio_audit.audit_perm_change (target_user_id, occurred_at DESC) WHERE target_user_id IS NOT NULL;
CREATE INDEX idx_audit_perm_change_target_role ON eaio_audit.audit_perm_change (target_role_id, occurred_at DESC) WHERE target_role_id IS NOT NULL;
CREATE INDEX idx_audit_perm_change_type ON eaio_audit.audit_perm_change (change_type, occurred_at DESC);
CREATE INDEX idx_audit_perm_change_seq ON eaio_audit.audit_perm_change (chain_key, chain_seq);
CREATE UNIQUE INDEX uk_audit_perm_change_uid ON eaio_audit.audit_perm_change (event_uid);
CREATE UNIQUE INDEX uk_audit_perm_change_seq ON eaio_audit.audit_perm_change (chain_key, chain_seq);

CREATE TABLE eaio_audit.audit_fin_trail (
    id                BIGINT        NOT NULL,
    event_uid         UUID          NOT NULL,
    chain_key         VARCHAR(64)   NOT NULL DEFAULT 'FIN:GLOBAL',
    chain_seq         BIGINT        NOT NULL,
    occurred_at       TIMESTAMPTZ   NOT NULL,
    biz_type          VARCHAR(32)   NOT NULL,
    biz_id            VARCHAR(64)   NOT NULL,
    period            VARCHAR(16)   NOT NULL,
    action            VARCHAR(32)   NOT NULL,
    amount            NUMERIC(24,6),
    currency          VARCHAR(8),
    org_id            BIGINT        NOT NULL DEFAULT 0,
    operator_id       BIGINT        NOT NULL DEFAULT 0,
    operator_name     VARCHAR(128),
    summary           VARCHAR(512),
    detail            JSONB,
    result            VARCHAR(16)   NOT NULL,
    error_code        INTEGER,
    trace_id          VARCHAR(64),
    source            VARCHAR(16)   NOT NULL DEFAULT 'SYNC',
    prev_hash         CHAR(64)      NOT NULL,
    row_hash          CHAR(64)      NOT NULL,
    hash_algo         VARCHAR(16)   NOT NULL DEFAULT 'SHA-256',
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_fin_trail PRIMARY KEY (id),
    CONSTRAINT ck_audit_fin_trail_biz_type CHECK (biz_type IN ('VOUCHER','ARAP','RECONCILE','REPORT','FUND','ASSET','BUDGET')),
    CONSTRAINT ck_audit_fin_trail_result CHECK (result IN ('SUCCESS','FAILURE')),
    CONSTRAINT ck_audit_fin_trail_source CHECK (source IN ('SYNC','ASYNC','IMPORT','RETRY')),
    CONSTRAINT ck_audit_fin_trail_period CHECK (period ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_audit_fin_trail_amount CHECK (amount IS NULL OR currency IS NOT NULL),
    CONSTRAINT ck_audit_fin_trail_chain_seq CHECK (chain_seq > 0)
);
COMMENT ON TABLE eaio_audit.audit_fin_trail IS '财务专项审计轨迹（append-only，独立哈希链 FIN:*）';
CREATE INDEX idx_audit_fin_trail_period ON eaio_audit.audit_fin_trail (period, biz_type, occurred_at DESC);
CREATE INDEX idx_audit_fin_trail_biz ON eaio_audit.audit_fin_trail (biz_type, biz_id, occurred_at DESC);
CREATE INDEX idx_audit_fin_trail_org ON eaio_audit.audit_fin_trail (org_id, period, occurred_at DESC);
CREATE INDEX idx_audit_fin_trail_operator ON eaio_audit.audit_fin_trail (operator_id, occurred_at DESC);
CREATE INDEX idx_audit_fin_trail_amount ON eaio_audit.audit_fin_trail (amount) WHERE amount IS NOT NULL;
CREATE INDEX idx_audit_fin_trail_seq ON eaio_audit.audit_fin_trail (chain_key, chain_seq);
CREATE UNIQUE INDEX uk_audit_fin_trail_uid ON eaio_audit.audit_fin_trail (event_uid);
CREATE UNIQUE INDEX uk_audit_fin_trail_seq ON eaio_audit.audit_fin_trail (chain_key, chain_seq);

CREATE TABLE eaio_audit.audit_chain_root (
    id                BIGINT       NOT NULL,
    chain_key         VARCHAR(64)  NOT NULL,
    from_seq          BIGINT       NOT NULL,
    to_seq            BIGINT       NOT NULL,
    root_hash         CHAR(64),
    computed_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    row_count         BIGINT       NOT NULL,
    verified          BOOLEAN      NOT NULL,
    mismatch_seq      BIGINT,
    mismatch_type     VARCHAR(32),
    elapsed_ms        INTEGER,
    job_run_id        VARCHAR(64),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_chain_root PRIMARY KEY (id),
    CONSTRAINT ck_audit_chain_root_range CHECK (from_seq > 0 AND to_seq >= from_seq),
    CONSTRAINT ck_audit_chain_root_count CHECK (row_count >= 0),
    CONSTRAINT ck_audit_chain_root_verified CHECK (
        (verified = TRUE AND mismatch_seq IS NULL AND root_hash IS NOT NULL) OR
        (verified = FALSE AND mismatch_seq IS NOT NULL)),
    CONSTRAINT ck_audit_chain_root_type CHECK (mismatch_type IS NULL OR mismatch_type IN (
        'PREV_HASH_MISMATCH','ROW_HASH_MISMATCH','SEQ_GAP','ALGO_UNSUPPORTED'))
);
COMMENT ON TABLE eaio_audit.audit_chain_root IS '哈希链校验根（append-only）';
CREATE INDEX idx_audit_chain_root_key_time ON eaio_audit.audit_chain_root (chain_key, computed_at DESC);
CREATE UNIQUE INDEX uk_audit_chain_root_seg ON eaio_audit.audit_chain_root (chain_key, from_seq, to_seq, computed_at);

CREATE TABLE eaio_audit.audit_archive (
    id                BIGINT       NOT NULL,
    chain_key         VARCHAR(64)  NOT NULL,
    from_time         TIMESTAMPTZ  NOT NULL,
    to_time           TIMESTAMPTZ  NOT NULL,
    from_seq          BIGINT,
    to_seq            BIGINT,
    row_count         BIGINT       NOT NULL DEFAULT 0,
    object_key        VARCHAR(512),
    file_id           BIGINT,
    checksum          CHAR(64),
    compression       VARCHAR(16),
    status            VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    fail_reason       VARCHAR(512),
    root_id           BIGINT,
    detached_at       TIMESTAMPTZ,
    dropped_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    updated_at        TIMESTAMPTZ,
    updated_by        BIGINT,
    version           INTEGER      NOT NULL DEFAULT 0,
    deleted           BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_audit_archive PRIMARY KEY (id),
    CONSTRAINT ck_audit_archive_range CHECK (to_time > from_time),
    CONSTRAINT ck_audit_archive_status CHECK (status IN ('PENDING','EXPORTED','UPLOADED','ARCHIVED','FAILED','RESTORED')),
    CONSTRAINT ck_audit_archive_count CHECK (row_count >= 0)
);
COMMENT ON TABLE eaio_audit.audit_archive IS '审计归档批次台账';
CREATE INDEX idx_audit_archive_chain_time ON eaio_audit.audit_archive (chain_key, from_time DESC);
CREATE INDEX idx_audit_archive_status ON eaio_audit.audit_archive (status) WHERE status <> 'ARCHIVED';
CREATE UNIQUE INDEX uk_audit_archive_seg ON eaio_audit.audit_archive (chain_key, from_time, to_time) WHERE deleted = FALSE;

CREATE TABLE eaio_audit.audit_alert_rule (
    id                BIGINT       NOT NULL,
    rule_code         VARCHAR(64)  NOT NULL,
    rule_name         VARCHAR(128) NOT NULL,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    level             SMALLINT     NOT NULL DEFAULT 2,
    scope             VARCHAR(64)  NOT NULL DEFAULT 'ALL',
    match_expr        VARCHAR(1024) NOT NULL,
    window_seconds    INTEGER,
    threshold         INTEGER,
    notify_channel    VARCHAR(16)  NOT NULL DEFAULT 'SITE',
    notify_target     VARCHAR(512),
    builtin           BOOLEAN      NOT NULL DEFAULT FALSE,
    remark            VARCHAR(512),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    updated_at        TIMESTAMPTZ,
    updated_by        BIGINT,
    version           INTEGER      NOT NULL DEFAULT 0,
    deleted           BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_audit_alert_rule PRIMARY KEY (id),
    CONSTRAINT ck_audit_alert_rule_level CHECK (level BETWEEN 1 AND 3),
    CONSTRAINT ck_audit_alert_rule_channel CHECK (notify_channel IN ('SITE','NONE'))
);
COMMENT ON TABLE eaio_audit.audit_alert_rule IS '审计告警规则';
CREATE UNIQUE INDEX uk_audit_alert_rule_code ON eaio_audit.audit_alert_rule (rule_code) WHERE deleted = FALSE;
CREATE INDEX idx_audit_alert_rule_enabled ON eaio_audit.audit_alert_rule (enabled) WHERE deleted = FALSE;

CREATE TABLE eaio_audit.audit_alert (
    id                BIGINT       NOT NULL,
    rule_code         VARCHAR(64)  NOT NULL,
    level             SMALLINT     NOT NULL,
    fingerprint       VARCHAR(64)  NOT NULL,
    subject_key       VARCHAR(128),
    chain_key         VARCHAR(64),
    event_uid         UUID,
    window_start      TIMESTAMPTZ,
    hit_value         NUMERIC(24,6),
    detail            VARCHAR(2048) NOT NULL,
    notify_channel    VARCHAR(16),
    notify_status     VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    notify_attempts   SMALLINT     NOT NULL DEFAULT 0,
    notify_error      VARCHAR(512),
    ack_status        VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    ack_by            BIGINT,
    ack_at            TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_audit_alert PRIMARY KEY (id),
    CONSTRAINT ck_audit_alert_level CHECK (level BETWEEN 1 AND 3),
    CONSTRAINT ck_audit_alert_notify CHECK (notify_status IN ('PENDING','SENT','FAILED','SKIPPED')),
    CONSTRAINT ck_audit_alert_ack CHECK (ack_status IN ('OPEN','ACKED','ESCALATED','CLOSED')),
    CONSTRAINT ck_audit_alert_ack_consistency CHECK (
        (ack_status = 'OPEN' AND ack_at IS NULL) OR (ack_status <> 'OPEN'))
);
COMMENT ON TABLE eaio_audit.audit_alert IS '审计告警命中记录（仅 ack_* 可更新）';
CREATE UNIQUE INDEX uk_audit_alert_fingerprint ON eaio_audit.audit_alert (fingerprint);
CREATE INDEX idx_audit_alert_time ON eaio_audit.audit_alert (created_at DESC);
CREATE INDEX idx_audit_alert_status ON eaio_audit.audit_alert (ack_status, level DESC, created_at DESC);
CREATE INDEX idx_audit_alert_rule ON eaio_audit.audit_alert (rule_code, created_at DESC);
CREATE INDEX idx_audit_alert_chain ON eaio_audit.audit_alert (chain_key, created_at DESC) WHERE chain_key IS NOT NULL;

CREATE TABLE eaio_audit.audit_query_preset (
    id                BIGINT       NOT NULL,
    preset_code       VARCHAR(64)  NOT NULL,
    preset_name       VARCHAR(128) NOT NULL,
    preset_type       VARCHAR(16)  NOT NULL DEFAULT 'QUERY',
    preset_json       JSONB        NOT NULL,
    owner_user_id     BIGINT,
    org_id            BIGINT       NOT NULL DEFAULT 0,
    shared            BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order        INTEGER      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        BIGINT       NOT NULL DEFAULT 0,
    updated_at        TIMESTAMPTZ,
    updated_by        BIGINT,
    version           INTEGER      NOT NULL DEFAULT 0,
    deleted           BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_audit_query_preset PRIMARY KEY (id),
    CONSTRAINT ck_audit_query_preset_type CHECK (preset_type IN ('QUERY','SYSTEM'))
);
COMMENT ON TABLE eaio_audit.audit_query_preset IS '审计检索预设与链冻结标记';
CREATE UNIQUE INDEX uk_audit_query_preset_code ON eaio_audit.audit_query_preset (preset_code, owner_user_id) WHERE deleted = FALSE;
CREATE INDEX idx_audit_query_preset_owner ON eaio_audit.audit_query_preset (owner_user_id, org_id) WHERE deleted = FALSE;
CREATE INDEX idx_audit_query_preset_type ON eaio_audit.audit_query_preset (preset_type) WHERE preset_type = 'SYSTEM';

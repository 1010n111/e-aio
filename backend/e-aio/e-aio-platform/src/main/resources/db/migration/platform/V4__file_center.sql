
CREATE TABLE eaio_platform.file (
    id              BIGINT       NOT NULL,
    original_name   VARCHAR(255) NOT NULL,
    extension       VARCHAR(32),
    content_type    VARCHAR(128),
    size_bytes      BIGINT       NOT NULL,
    sha256          CHAR(64)     NOT NULL,
    storage_type    VARCHAR(32)  NOT NULL DEFAULT 'LOCAL',
    storage_path    VARCHAR(512) NOT NULL,
    uploader_id     BIGINT,
    uploader_org_id BIGINT       NOT NULL DEFAULT 0,
    source          VARCHAR(32)  NOT NULL DEFAULT 'UPLOAD',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      BIGINT,
    updated_at      TIMESTAMPTZ,
    updated_by      BIGINT,
    version         INT          NOT NULL DEFAULT 0,
    deleted         BOOLEAN      NOT NULL DEFAULT false,
    CONSTRAINT pk_file PRIMARY KEY (id),
    CONSTRAINT ck_file_storage_type CHECK (storage_type IN ('LOCAL', 'S3')),
    CONSTRAINT ck_file_source CHECK (source IN ('UPLOAD', 'CHUNK', 'EXPORT', 'IMPORT_ERROR', 'TEMPLATE')),
    CONSTRAINT ck_file_size CHECK (size_bytes >= 0)
);
CREATE INDEX idx_file_sha256 ON eaio_platform.file (sha256);
CREATE INDEX idx_file_uploader ON eaio_platform.file (uploader_id);
CREATE INDEX idx_file_org ON eaio_platform.file (uploader_org_id);
CREATE INDEX idx_file_created_at ON eaio_platform.file (created_at);
CREATE INDEX idx_file_deleted_at ON eaio_platform.file (updated_at) WHERE deleted = true;
CREATE INDEX idx_file_orphan ON eaio_platform.file (created_at) WHERE deleted = false;
COMMENT ON TABLE eaio_platform.file IS '文件元数据；二进制在存储适配器（本地盘/S3），库内只存元数据与存储路径';
COMMENT ON COLUMN eaio_platform.file.storage_type IS '写入后不可变：下载/删除按行选择适配器（P1-C5），否则切换存储会导致历史文件读不到';
COMMENT ON COLUMN eaio_platform.file.sha256 IS '服务端重算的摘要（不信任客户端）：只用于完整性校验与导入任务冲突检测，不做秒传/物理去重（3.3.7）';

CREATE TABLE eaio_platform.file_upload_session (
    id            BIGINT       NOT NULL,
    upload_id     VARCHAR(64)  NOT NULL,
    file_name     VARCHAR(255) NOT NULL,
    extension     VARCHAR(32),
    expected_size BIGINT       NOT NULL,
    chunk_size    INT          NOT NULL,
    chunk_total   INT          NOT NULL,
    sha256        CHAR(64),
    storage_type  VARCHAR(32)  NOT NULL DEFAULT 'LOCAL',
    status        VARCHAR(32)  NOT NULL DEFAULT 'OPEN',
    expire_time   TIMESTAMPTZ  NOT NULL,
    file_id       BIGINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by    BIGINT,
    updated_at    TIMESTAMPTZ,
    updated_by    BIGINT,
    version       INT          NOT NULL DEFAULT 0,
    deleted       BOOLEAN      NOT NULL DEFAULT false,
    CONSTRAINT pk_file_upload_session PRIMARY KEY (id),
    CONSTRAINT ck_file_upload_session_status CHECK (status IN ('OPEN', 'MERGING', 'DONE', 'EXPIRED', 'FAILED')),
    CONSTRAINT ck_file_upload_session_chunk CHECK (chunk_total > 0 AND chunk_size > 0),
    CONSTRAINT fk_file_upload_session_file FOREIGN KEY (file_id) REFERENCES eaio_platform.file (id)
);
CREATE UNIQUE INDEX uk_file_upload_session_upload_id ON eaio_platform.file_upload_session (upload_id);
CREATE INDEX idx_file_upload_session_status_expire ON eaio_platform.file_upload_session (status, expire_time);
CREATE INDEX idx_file_upload_session_status_created ON eaio_platform.file_upload_session (status, created_at);
COMMENT ON COLUMN eaio_platform.file_upload_session.upload_id IS '客户端生成的 UUID；与 chunk_index 一起构成"重传同一片"的幂等身份（3.3.3）';

CREATE TABLE eaio_platform.file_chunk (
    id           BIGINT       NOT NULL,
    session_id   BIGINT       NOT NULL,
    chunk_index  INT          NOT NULL,
    chunk_size   INT          NOT NULL,
    sha256       CHAR(64)     NOT NULL,
    storage_path VARCHAR(512) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   BIGINT,
    CONSTRAINT pk_file_chunk PRIMARY KEY (id),
    CONSTRAINT ck_file_chunk_index CHECK (chunk_index >= 0),
    CONSTRAINT fk_file_chunk_session FOREIGN KEY (session_id) REFERENCES eaio_platform.file_upload_session (id)
);
CREATE UNIQUE INDEX uk_file_chunk_session_index ON eaio_platform.file_chunk (session_id, chunk_index);
COMMENT ON TABLE eaio_platform.file_chunk IS '分片元数据；唯一键 (session_id, chunk_index) 使"重传同一片"天然幂等（UPSERT 覆盖写）';

CREATE TABLE eaio_platform.file_binding (
    id         BIGINT      NOT NULL,
    file_id    BIGINT      NOT NULL,
    biz_type   VARCHAR(64) NOT NULL,
    biz_id     BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by BIGINT,
    CONSTRAINT pk_file_binding PRIMARY KEY (id),
    CONSTRAINT fk_file_binding_file FOREIGN KEY (file_id) REFERENCES eaio_platform.file (id)
);
CREATE UNIQUE INDEX uk_file_binding_triple ON eaio_platform.file_binding (file_id, biz_type, biz_id);
CREATE INDEX idx_file_binding_biz ON eaio_platform.file_binding (biz_type, biz_id);
COMMENT ON COLUMN eaio_platform.file_binding.biz_type IS '业务类型后缀（如 crm.customer）；platform 不解释其含义，只做索引';

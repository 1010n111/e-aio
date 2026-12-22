
CREATE TABLE eaio_platform.dict_type (
    id         BIGINT       NOT NULL,
    type_code  VARCHAR(64)  NOT NULL,
    type_name  VARCHAR(128) NOT NULL,
    status     VARCHAR(32)  NOT NULL DEFAULT 'ENABLED',
    builtin    BOOLEAN      NOT NULL DEFAULT false,
    remark     VARCHAR(255),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by BIGINT,
    updated_at TIMESTAMPTZ,
    updated_by BIGINT,
    version    INT          NOT NULL DEFAULT 0,
    deleted    BOOLEAN      NOT NULL DEFAULT false,
    CONSTRAINT pk_dict_type PRIMARY KEY (id),
    CONSTRAINT ck_dict_type_status CHECK (status IN ('ENABLED', 'DISABLED'))
);
CREATE UNIQUE INDEX uk_dict_type_code ON eaio_platform.dict_type (type_code) WHERE deleted = false;
CREATE INDEX idx_dict_type_status ON eaio_platform.dict_type (status);
COMMENT ON TABLE eaio_platform.dict_type IS '字典类型；内置类型 builtin=true 不可删除';

CREATE TABLE eaio_platform.dict_item (
    id         BIGINT       NOT NULL,
    type_code  VARCHAR(64)  NOT NULL,
    item_value VARCHAR(128) NOT NULL,
    item_label VARCHAR(128) NOT NULL,
    sort_no    INT          NOT NULL DEFAULT 0,
    status     VARCHAR(32)  NOT NULL DEFAULT 'ENABLED',
    is_default BOOLEAN      NOT NULL DEFAULT false,
    ext_json   JSONB,
    remark     VARCHAR(255),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by BIGINT,
    updated_at TIMESTAMPTZ,
    updated_by BIGINT,
    version    INT          NOT NULL DEFAULT 0,
    deleted    BOOLEAN      NOT NULL DEFAULT false,
    CONSTRAINT pk_dict_item PRIMARY KEY (id),
    CONSTRAINT ck_dict_item_status CHECK (status IN ('ENABLED', 'DISABLED'))
);
CREATE UNIQUE INDEX uk_dict_item_type_value ON eaio_platform.dict_item (type_code, item_value) WHERE deleted = false;
CREATE INDEX idx_dict_item_type_sort ON eaio_platform.dict_item (type_code, sort_no);
COMMENT ON COLUMN eaio_platform.dict_item.ext_json IS '前端渲染扩展（颜色/图标等）；不为每种扩展加列（3.2.4）';

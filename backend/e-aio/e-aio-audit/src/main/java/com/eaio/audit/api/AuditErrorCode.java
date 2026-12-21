package com.eaio.audit.api;

import com.eaio.common.api.BusinessErrorCode;

public enum AuditErrorCode implements BusinessErrorCode {
    AUDIT_EVENT_NOT_FOUND(22001, "审计事件不存在"),
    AUDIT_QUERY_RANGE_TOO_LARGE(22002, "审计查询区间过大或结果集超出上限"),
    AUDIT_CHAIN_RANGE_INVALID(22003, "哈希链区间非法"),
    AUDIT_CHAIN_BROKEN(22004, "哈希链校验失败，链已被冻结"),
    AUDIT_RECORD_IMMUTABLE(22005, "审计记录不可修改或删除（WORM）"),
    AUDIT_ARCHIVE_NOT_FOUND(22006, "归档批次不存在或归档文件不可读"),
    AUDIT_ARCHIVE_RUNNING(22007, "归档任务进行中，请稍后"),
    AUDIT_WRITE_ARGUMENT_INVALID(22008, "审计写入参数非法"),
    AUDIT_WRITE_BLOCKED(22009, "审计写入失败，操作已阻断（强审计）"),
    AUDIT_ALERT_RULE_INVALID(22010, "告警规则表达式无效"),
    AUDIT_ALERT_NOTIFY_FAILED(22011, "告警通知失败"),
    AUDIT_CHAIN_FROZEN(22012, "哈希链已冻结，写入被拒绝"),
    AUDIT_PROOF_RANGE_INVALID(22013, "证明导出区间超出上限"),
    AUDIT_DATA_SCOPE_DENIED(22014, "审计数据范围越界"),
    AUDIT_ARCHIVE_CHECKSUM_MISMATCH(22015, "归档批次校验和不匹配"),
    AUDIT_HASH_ALGO_UNSUPPORTED(22016, "审计哈希算法不受支持"),
    AUDIT_QUERY_PRESET_NOT_FOUND(22017, "审计检索预设不存在");

    private final int code;
    private final String message;

    AuditErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}

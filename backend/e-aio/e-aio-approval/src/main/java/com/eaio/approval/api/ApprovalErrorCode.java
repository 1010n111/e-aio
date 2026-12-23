package com.eaio.approval.api;

import com.eaio.common.api.BusinessErrorCode;

public enum ApprovalErrorCode implements BusinessErrorCode {
    APR_RULE_NOT_FOUND(24001, "审批规则不存在"),
    APR_RULE_INVALID(24002, "审批规则非法"),
    APR_RULE_CODE_DUPLICATED(24003, "规则编码重复"),
    APR_NO_RULE_MATCHED(24004, "无匹配审批规则"),
    APR_TARGET_DEFINITION_INVALID(24005, "规则目标定义非法"),
    APR_RECORD_NOT_FOUND(24006, "审批记录不存在"),
    APR_RECORD_IMMUTABLE(24007, "审批记录不可修改"),
    APR_COMMENT_REQUIRED(24008, "缺少审批意见"),
    APR_ATTACHMENT_INVALID(24009, "附件非法"),
    APR_INSTANCE_NOT_FOUND(24010, "审批实例不存在"),
    APR_ACTION_NOT_ALLOWED(24011, "审批动作不允许"),
    APR_STATS_RANGE_TOO_LARGE(24012, "统计时间窗过大"),
    APR_VIEW_DENIED(24013, "无权查看审批详情"),
    APR_SUBMIT_DUPLICATED(24014, "重复提交审批"),
    APR_RULE_ORG_INVALID(24015, "规则组织非法");

    private final int code;
    private final String message;

    ApprovalErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}

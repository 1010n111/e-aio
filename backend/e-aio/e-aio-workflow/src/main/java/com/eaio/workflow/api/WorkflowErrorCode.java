package com.eaio.workflow.api;

import com.eaio.common.api.BusinessErrorCode;

public enum WorkflowErrorCode implements BusinessErrorCode {
    WF_ERROR(23000, "工作流通用失败"),
    WF_DEFINITION_NOT_FOUND(23001, "流程定义不存在"),
    WF_DEFINITION_STATUS_INVALID(23002, "定义状态不允许该操作"),
    WF_DEFINITION_VALIDATION_FAILED(23003, "BPMN 校验失败"),
    WF_DEFINITION_VERSION_CONFLICT(23004, "定义版本号并发冲突"),
    WF_INSTANCE_NOT_FOUND(23006, "流程实例不存在"),
    WF_INSTANCE_STATE_INVALID(23007, "实例状态不允许该操作"),
    WF_INSTANCE_ACTIVE_DUPLICATED(23008, "同一单据已有活动实例"),
    WF_TASK_NOT_FOUND(23009, "任务不存在"),
    WF_TASK_NOT_ASSIGNEE(23010, "非当前办理人"),
    WF_TASK_STATE_CONFLICT(23011, "任务状态冲突或已处理"),
    WF_NO_ELIGIBLE_APPROVER(23012, "无可选审批人"),
    WF_SOD_CONFLICT(23013, "SoD 冲突导致无可用审批人"),
    WF_FORM_TEMPLATE_NOT_FOUND(23014, "表单模板不存在"),
    WF_FORM_SCHEMA_INVALID(23015, "表单 Schema 非法"),
    WF_FORM_DATA_INVALID(23016, "表单数据校验失败"),
    WF_FORM_TEMPLATE_STATUS_INVALID(23017, "表单模板状态不允许该操作"),
    WF_CONDITION_INVALID(23018, "流程条件非法"),
    WF_VARIABLE_INVALID(23019, "流程变量非法"),
    WF_FLOWABLE_ERROR(23020, "流程引擎执行失败"),
    WF_ADD_SIGN_NOT_ALLOWED(23021, "当前节点不允许加签"),
    WF_TRANSFER_TARGET_INVALID(23022, "转办目标非法"),
    WF_CROSS_ORG_GRANT_FAILED(23023, "跨组织授权失败"),
    WF_URGE_TOO_FREQUENT(23025, "催办过于频繁"),
    WF_BIZ_RESOURCE_REQUIRED(23026, "流程定义缺少业务资源码"),
    WF_WITHDRAW_NOT_ALLOWED(23027, "不允许撤回");

    private final int code;
    private final String message;

    WorkflowErrorCode(int code, String message) {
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

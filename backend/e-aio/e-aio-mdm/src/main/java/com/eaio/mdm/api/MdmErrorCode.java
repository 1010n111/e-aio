package com.eaio.mdm.api;

import com.eaio.common.api.BusinessErrorCode;

public enum MdmErrorCode implements BusinessErrorCode {
    MDM_TYPE_NOT_FOUND(25001, "类型不存在"),
    MDM_TYPE_CODE_DUPLICATE(25002, "类型编码重复"),
    MDM_TYPE_DISABLED(25003, "类型已停用"),
    MDM_TYPE_HAS_INSTANCE(25004, "类型下存在实例"),
    MDM_ATTRIBUTE_NOT_FOUND(25005, "属性不存在"),
    MDM_ATTRIBUTE_CODE_DUPLICATE(25006, "属性编码重复"),
    MDM_ATTRIBUTE_IN_USE(25007, "属性被使用或约束冲突"),
    MDM_ATTRIBUTE_TYPE_CHANGE_FORBIDDEN(25008, "属性类型不可改"),
    MDM_CATEGORY_NOT_FOUND(25009, "分类不存在"),
    MDM_CATEGORY_CODE_DUPLICATE(25010, "分类编码重复"),
    MDM_CATEGORY_HAS_CHILDREN(25011, "分类有子节点"),
    MDM_CATEGORY_HAS_INSTANCE(25012, "分类被实例引用"),
    MDM_CATEGORY_TYPE_MISMATCH(25013, "分类与类型不匹配"),
    MDM_CODE_RULE_NOT_FOUND(25021, "编码规则不存在"),
    MDM_CODE_RULE_INVALID(25022, "编码规则非法"),
    MDM_CODE_DUPLICATE(25023, "编码重复"),
    MDM_CODE_GENERATE_FAILED(25024, "编码生成失败"),
    MDM_CODE_MANUAL_NOT_ALLOWED(25025, "不允许手工编码"),
    MDM_INSTANCE_NOT_FOUND(25031, "实例不存在或不可见"),
    MDM_INSTANCE_STATUS_INVALID(25032, "实例状态不允许该操作"),
    MDM_INSTANCE_NOT_DELETABLE(25033, "仅草稿可删除"),
    MDM_INSTANCE_VALIDATION_FAILED(25034, "实例校验失败"),
    MDM_ATTRIBUTE_UNKNOWN(25035, "未知属性"),
    MDM_ATTRIBUTE_REQUIRED_MISSING(25036, "必填属性缺失"),
    MDM_ATTRIBUTE_TYPE_MISMATCH(25037, "属性类型不匹配"),
    MDM_ATTRIBUTE_VALUE_INVALID(25038, "属性值不合规则"),
    MDM_ATTRIBUTE_UNIQUE_DUPLICATE(25039, "属性值重复"),
    MDM_ATTRIBUTE_REF_INVALID(25040, "引用属性无效"),
    MDM_VERSION_CONFLICT(25041, "版本冲突"),
    MDM_CHANGE_NOT_FOUND(25051, "变更申请不存在"),
    MDM_CHANGE_STATUS_INVALID(25052, "变更状态不允许"),
    MDM_CHANGE_APPROVAL_MISSING(25053, "审批实例缺失"),
    MDM_CHANGE_APPLY_FAILED(25054, "变更应用失败"),
    MDM_CHANGE_NOT_WITHDRAWABLE(25055, "不可撤回"),
    MDM_MERGE_SELF(25061, "保留者与被合并者相同"),
    MDM_MERGE_STATUS_INVALID(25062, "合并对象状态不允许"),
    MDM_MERGE_ALREADY_MERGED(25063, "已被合并"),
    MDM_MERGE_SURVIVOR_NOT_ACTIVE(25064, "保留者非 ACTIVE"),
    MDM_DEDUP_QUERY_INVALID(25065, "查重参数非法"),
    MDM_ORG_FORBIDDEN(25071, "组织无权维护"),
    MDM_ORG_REQUIRED(25072, "缺少组织上下文"),
    MDM_VISIBILITY_FORBIDDEN(25073, "可见性不允许"),
    MDM_FEED_CURSOR_INVALID(25081, "分发游标非法"),
    MDM_FEED_TARGET_INVALID(25082, "分发目标非法"),
    MDM_APPROVAL_UNAVAILABLE(25091, "审批服务不可用"),
    MDM_IAM_UNAVAILABLE(25092, "组织服务不可用"),
    MDM_OUTBOX_DEAD(25093, "事件死信");

    private final int code;
    private final String message;

    MdmErrorCode(int code, String message) {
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

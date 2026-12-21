package com.eaio.iam.api;

import com.eaio.common.api.BusinessErrorCode;

/**
 * IAM 错误码表（P1-4 册 7.1，段 21000–21999，本册唯一号源）。
 */
public enum IamErrorCode implements BusinessErrorCode {

    LOGIN_FAILED(21001, "用户名或密码错误"),
    ACCOUNT_LOCKED(21002, "账号已锁定，请稍后重试"),
    ACCOUNT_DISABLED(21003, "账号已停用"),
    CAPTCHA_INVALID(21004, "验证码错误或已过期"),
    TOKEN_INVALID(21005, "令牌无效或已失效"),
    REFRESH_TOKEN_INVALID(21006, "刷新令牌无效或已被使用"),
    MFA_VERIFY_FAILED(21007, "动态口令校验失败"),
    PASSWORD_POLICY_VIOLATION(21008, "密码不符合安全策略"),

    ORG_NOT_FOUND(21010, "组织节点不存在"),
    ORG_TREE_CYCLE(21011, "组织移动会形成环"),
    ORG_HAS_CHILDREN(21012, "组织存在下级，不可删除"),
    ORG_STATE_NOT_ALLOWED(21013, "组织当前状态不允许该操作"),
    DATA_SCOPE_DENIED(21014, "超出数据权限范围"),
    ORG_CODE_DUPLICATED(21015, "组织编码已存在"),
    ORG_MOVE_TOO_LARGE(21016, "组织子树过大，需分批移动"),
    ORG_DEPTH_EXCEEDED(21017, "组织层级超出上限"),
    ORG_HAS_ACTIVE_MEMBERS(21018, "组织下仍有在职人员或生效授权"),

    ROLE_NOT_FOUND(21020, "角色不存在"),
    ROLE_INHERITED(21021, "角色被继承，不可删除"),
    ROLE_CODE_DUPLICATED(21022, "角色编码已存在"),
    ROLE_TEMPLATE_NOT_ASSIGNABLE(21023, "集团模板角色不可直接分配给用户"),
    ROLE_IN_USE(21024, "角色已被分配或存在生效授权"),
    ROLE_INHERIT_INVALID(21025, "角色继承链非法（成环或超深）"),

    PERMISSION_NOT_FOUND(21030, "权限点不存在"),
    PERMISSION_DENIED(21031, "无权限执行该操作"),
    FIELD_PERMISSION_DENIED(21032, "字段权限不足（不可编辑）"),
    PERMISSION_CODE_DUPLICATED(21033, "权限码已存在"),
    PERMISSION_IN_USE(21034, "权限点存在子节点或被角色引用"),
    DATA_SCOPE_RULE_NOT_FOUND(21035, "数据范围规则不存在"),
    DATA_SCOPE_RULE_CONFLICT(21036, "数据范围规则冲突"),
    DATA_SCOPE_TOO_WIDE(21037, "数据权限组织范围过大"),
    AUTHZ_CONFIG_INVALID(21038, "字段权限或 ABAC 策略配置非法"),

    SOD_CONFLICT(21040, "违反职责分离约束"),
    SOD_RULE_DUPLICATED(21041, "SoD 规则重复"),
    SOD_RULE_NOT_FOUND(21042, "SoD 规则不存在"),
    SOD_EXEMPTION_INVALID(21043, "SoD 豁免无效或已过期"),

    SSO_CONFIG_INVALID(21050, "SSO 配置错误"),
    LDAP_CONNECT_FAILED(21051, "LDAP 连接或绑定失败"),
    SSO_ASSERTION_INVALID(21052, "SSO 断言或回调校验失败"),
    IDP_MAPPING_FAILED(21053, "外部身份与本地账号映射失败"),
    IDP_BINDING_REQUIRED(21054, "该外部身份未绑定本地账号"),
    LDAP_USER_NOT_FOUND(21055, "目录中不存在该用户"),
    IDP_UNAVAILABLE(21056, "外部身份提供方不可用"),
    IDP_BINDING_DUPLICATED(21057, "该外部身份已绑定其他账号"),

    USERNAME_DUPLICATED(21060, "用户名已存在"),
    MOBILE_DUPLICATED(21061, "手机号已存在"),
    EMAIL_DUPLICATED(21062, "邮箱已存在"),
    USER_NOT_FOUND(21063, "用户不存在"),
    EMPLOYEE_NOT_FOUND(21064, "员工档案不存在"),
    USER_ORG_AMBIGUOUS(21065, "用户存在多个组织挂载，请指定组织"),
    USER_STILL_EMPLOYED(21066, "用户仍在职，不可删除"),
    ID_CARD_DUPLICATED(21067, "证件号已存在"),
    EMPLOYEE_NO_DUPLICATED(21068, "员工编号已存在"),

    SESSION_REVOKED(21070, "会话已撤销"),
    SESSION_NOT_FOUND(21071, "会话不存在或已过期"),
    PASSWORD_EXPIRED(21072, "密码已过期，请修改"),
    SESSION_LIMIT_EXCEEDED(21073, "在线会话数超限，已下线最久未用会话"),

    DATA_MODIFIED(21080, "数据已被他人修改，请刷新后重试"),
    EVENT_PUBLISH_FAILED(21081, "事件发布失败"),
    EVENT_ALREADY_CONSUMED(21082, "事件已消费（幂等拦截）"),
    ACCESS_GRANT_INVALID(21083, "跨组织授权无效或已过期"),
    TENANT_CONTEXT_MISSING(21084, "缺少组织上下文"),
    TENANT_CONTEXT_INVALID(21085, "当前组织上下文非法"),

    CONTACT_NOT_VISIBLE(21090, "无数据权限查看该联系人"),
    SERVICE_ACCOUNT_LOGIN_FORBIDDEN(21091, "服务账号不允许交互登录"),
    FIELD_DECRYPT_FAILED(21092, "字段解密失败（密钥缺失或版本不匹配）");

    private final int code;
    private final String message;

    IamErrorCode(int code, String message) {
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

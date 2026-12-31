package com.eaio.portal.api;

import com.eaio.common.api.BusinessErrorCode;

public enum PortalErrorCode implements BusinessErrorCode {
    MESSAGE_NOT_FOUND(27001, "消息不存在或不可见"),
    MESSAGE_ACCESS_DENIED(27002, "无权访问消息"),
    MESSAGE_EXPIRED(27003, "消息已过期"),
    MESSAGE_CATEGORY_INVALID(27004, "消息分类非法"),
    NOTIFY_TEMPLATE_MISSING(27005, "通知模板缺失或渲染失败"),
    NOTIFY_CHANNEL_UNSUPPORTED(27006, "通知渠道不支持"),
    NOTIFY_RECEIVER_INVALID(27007, "收件人非法"),
    NOTIFY_CONTENT_INVALID(27008, "通知内容非法"),
    NOTIFY_IDEMPOTENCY_REQUIRED(27009, "异步通知幂等键缺失"),
    NOTIFY_TASK_NOT_FOUND(27010, "通知任务不存在"),
    NOTIFY_TASK_STATUS_INVALID(27011, "通知任务状态不允许重试"),
    NOTIFY_CHANNEL_NOT_CONFIGURED(27012, "通知渠道未配置或未启用"),
    QUICK_ENTRY_NOT_FOUND(27013, "快捷入口不存在"),
    QUICK_ENTRY_DUPLICATE(27014, "快捷入口重复或数量超限"),
    QUICK_ENTRY_FORBIDDEN(27015, "快捷入口路由非法或无权限"),
    PREFERENCE_KEY_INVALID(27016, "偏好键非法"),
    PREFERENCE_VALUE_INVALID(27017, "偏好值非法"),
    PROFILE_UPDATE_UNSUPPORTED(27018, "资料修改暂不支持"),
    PROFILE_UPDATE_FAILED(27019, "资料修改失败"),
    HANDOVER_EVENT_INVALID(27020, "交接事件载荷非法"),
    WORKBENCH_PROFILE_DEGRADED(27031, "工作台资料区块降级"),
    WORKBENCH_MENU_DEGRADED(27032, "工作台菜单区块降级"),
    WORKBENCH_TODO_DEGRADED(27033, "工作台待办区块降级"),
    WORKBENCH_NOTICE_DEGRADED(27034, "工作台公告区块降级");

    private final int code;
    private final String message;

    PortalErrorCode(int code, String message) {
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

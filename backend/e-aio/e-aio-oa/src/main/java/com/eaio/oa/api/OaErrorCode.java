package com.eaio.oa.api;

import com.eaio.common.api.BusinessErrorCode;

public enum OaErrorCode implements BusinessErrorCode {
    TODO_NOT_FOUND(26001, "待办不存在"),
    TODO_SOURCE_DUPLICATE(26002, "待办来源重复"),
    TODO_STATUS_INVALID(26003, "待办状态不允许该操作"),
    TODO_SOURCE_INVALID(26004, "待办来源非法"),
    TODO_ACCESS_DENIED(26005, "无权访问待办"),
    SCHEDULE_NOT_FOUND(26011, "日程不存在"),
    SCHEDULE_TIME_INVALID(26012, "日程时间非法"),
    SCHEDULE_STATUS_INVALID(26013, "日程状态不允许"),
    SCHEDULE_SOURCE_LOCKED(26014, "会议来源日程不可改时间"),
    SCHEDULE_ACCESS_DENIED(26015, "无权访问日程"),
    ROOM_NOT_FOUND(26021, "会议室不存在"),
    ROOM_CODE_DUPLICATE(26022, "会议室编码重复"),
    ROOM_DISABLED(26023, "会议室已停用"),
    ROOM_BOOKING_CONFLICT(26024, "会议室时段冲突或占用"),
    BOOKING_NOT_FOUND(26025, "预定不存在"),
    BOOKING_TIME_INVALID(26026, "预定时段非法"),
    BOOKING_ATTENDEE_INVALID(26027, "参与者非法"),
    BOOKING_STATUS_INVALID(26028, "预定状态不允许"),
    MINUTES_NOT_FOUND(26029, "纪要不存在"),
    MINUTES_ALREADY_PUBLISHED(26030, "纪要已发布不可修改"),
    DOC_NOT_FOUND(26041, "文档不存在或不可见"),
    DOC_NAME_DUPLICATE(26042, "文档名重复"),
    DOC_VERSION_CONFLICT(26043, "文档版本冲突"),
    DOC_VERSION_NOT_FOUND(26044, "文档版本不存在"),
    DOC_PERMISSION_DUPLICATE(26045, "授权重复"),
    DOC_ACCESS_DENIED(26046, "无文档权限"),
    DOC_FILE_BIND_FAILED(26047, "文件上传或绑定失败"),
    DOC_STATUS_INVALID(26048, "文档状态不允许"),
    KB_NOT_FOUND(26051, "知识库不存在"),
    KB_CATEGORY_NOT_FOUND(26052, "分类不存在"),
    KB_CATEGORY_HAS_CHILDREN(26053, "分类有子节点"),
    KB_CATEGORY_HAS_ARTICLE(26054, "分类被文章引用"),
    KB_ARTICLE_NOT_FOUND(26055, "文章不存在或不可见"),
    KB_ARTICLE_STATUS_INVALID(26056, "文章状态不允许"),
    KB_ARTICLE_NOT_PUBLISHED(26057, "文章未发布不可读"),
    KB_SEARCH_QUERY_INVALID(26058, "检索条件非法"),
    KB_CATEGORY_NAME_DUPLICATE(26059, "分类名重复"),
    CHAT_CONVERSATION_NOT_FOUND(26061, "会话不存在"),
    CHAT_GROUP_NAME_REQUIRED(26062, "群名必填"),
    CHAT_NOT_MEMBER(26063, "非会话成员"),
    CHAT_SINGLE_SELF_FORBIDDEN(26064, "不能与自己单聊"),
    CHAT_MEMBER_INVALID(26065, "成员非法"),
    CHAT_MESSAGE_TOO_LONG(26066, "消息过长或为空"),
    OUTBOX_EVENT_INVALID(26071, "事件载荷非法");

    private final int code;
    private final String message;

    OaErrorCode(int code, String message) {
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

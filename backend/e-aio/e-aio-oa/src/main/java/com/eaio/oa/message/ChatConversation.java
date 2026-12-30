package com.eaio.oa.message;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName("eaio_oa.chat_conversation")
public class ChatConversation {

    @TableId(type = IdType.INPUT)
    private Long id;
    private String type;
    private String singleKey;
    private String name;
    private Long ownerId;
    private Long orgId;
    private Instant lastMessageAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}

package com.eaio.oa.message;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_oa.chat_message")
public class ChatMessage {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long conversationId;
    private Long senderId;
    private String content;
    private String contentType;
    private String clientMsgId;
    private Instant createdAt;
    @TableLogic
    private Boolean deleted;
}

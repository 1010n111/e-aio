package com.eaio.oa.message;

import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ChatMessageDTO;
import com.eaio.oa.api.dto.CreateGroupCmd;
import com.eaio.oa.api.dto.ConversationDTO;
import com.eaio.oa.api.dto.GetMessagesCmd;
import com.eaio.oa.api.dto.MarkReadCmd;
import com.eaio.oa.api.dto.SendMessageCmd;
import com.eaio.oa.api.dto.SingleConversationCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/message")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MessageController {

    private final ChatService chatService;

    public MessageController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/GetConversations")
    @PreAuthorize("hasAuthority('oa:message:list')")
    public List<ConversationDTO> getConversations() {
        return chatService.listConversations(chatService.currentUserId());
    }

    @PostMapping("/GetMessages")
    @PreAuthorize("hasAuthority('oa:message:list')")
    public List<ChatMessageDTO> getMessages(@RequestBody(required = false) GetMessagesCmd cmd) {
        long userId = chatService.currentUserId();
        if (cmd == null || cmd.conversationId() == null) {
            throw new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        int limit = cmd.limit() == null ? 50 : cmd.limit();
        return chatService.listMessages(cmd.conversationId(), userId, cmd.beforeId(), limit);
    }

    @PostMapping("/GetOrCreateSingle")
    @PreAuthorize("hasAuthority('oa:message:send')")
    public ConversationDTO getOrCreateSingle(@RequestBody(required = false) SingleConversationCmd cmd) {
        if (cmd == null || cmd.targetUserId() == null) {
            throw new BusinessException(OaErrorCode.CHAT_MEMBER_INVALID);
        }
        return chatService.getOrCreateSingleForCurrent(cmd.targetUserId());
    }

    @PostMapping("/CreateGroup")
    @PreAuthorize("hasAuthority('oa:message:group')")
    public ConversationDTO createGroup(@RequestBody(required = false) CreateGroupCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(OaErrorCode.CHAT_GROUP_NAME_REQUIRED);
        }
        return chatService.createGroupForCurrent(cmd.name(), cmd.memberIds());
    }

    @PostMapping("/Send")
    @PreAuthorize("hasAuthority('oa:message:send')")
    public ChatMessageDTO send(@RequestBody(required = false) SendMessageCmd cmd) {
        long userId = chatService.currentUserId();
        if (cmd == null || cmd.conversationId() == null) {
            throw new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        return chatService.send(cmd.conversationId(), userId, cmd.content(), cmd.clientMsgId());
    }

    @PostMapping("/MarkRead")
    @PreAuthorize("hasAuthority('oa:message:list')")
    public void markRead(@RequestBody(required = false) MarkReadCmd cmd) {
        long userId = chatService.currentUserId();
        if (cmd == null || cmd.conversationId() == null) {
            throw new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        chatService.markRead(cmd.conversationId(), userId);
    }
}

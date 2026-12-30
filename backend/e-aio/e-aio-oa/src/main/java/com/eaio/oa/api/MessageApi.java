package com.eaio.oa.api;

import java.util.List;

import com.eaio.oa.api.dto.ChatMessageDTO;
import com.eaio.oa.api.dto.ConversationDTO;

public interface MessageApi {

    long sendMessage(long conversationId, long senderId, String content);

    long getOrCreateSingleConversation(long userA, long userB);

    long createGroup(long ownerId, String name, List<Long> memberIds);

    List<ConversationDTO> listConversations(long userId);

    List<ChatMessageDTO> listMessages(long conversationId, long userId, Long beforeId, int limit);
}

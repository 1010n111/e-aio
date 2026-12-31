package com.eaio.portal.message;

import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.MessageDTO;
import com.eaio.portal.api.dto.MessageQuery;
import com.eaio.portal.api.dto.MessageReceiptDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("portalMessageController")
@ConditionalOnProperty(name = "spring.datasource.url")
@RequestMapping("/portal/message")
public class MessageController {

    private final MessageService messageService;
    private final TenantCtxProvider tenantCtxProvider;

    public MessageController(MessageService messageService, TenantCtxProvider tenantCtxProvider) {
        this.messageService = messageService;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public PageResult<MessageDTO> getPage(@RequestBody(required = false) MessageQuery query) {
        return messageService.getPage(currentUserId(), query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public MessageDTO get(@RequestBody(required = false) MessageIdCmd cmd) {
        return messageService.get(currentUserId(), requireId(cmd));
    }

    @PostMapping("/Read")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public void read(@RequestBody(required = false) MessageIdCmd cmd) {
        messageService.read(currentUserId(), requireId(cmd));
    }

    @PostMapping("/ReadAll")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public void readAll(@RequestBody(required = false) MessageReadAllCmd cmd) {
        messageService.readAll(currentUserId(), cmd == null ? null : cmd.category());
    }

    @PostMapping("/GetUnreadCount")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public UnreadCountResult getUnreadCount() {
        return messageService.getUnreadCount(currentUserId());
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('portal:message:list')")
    public void delete(@RequestBody(required = false) MessageIdCmd cmd) {
        messageService.delete(currentUserId(), requireId(cmd));
    }

    @PostMapping("/Receipts")
    @PreAuthorize("hasAuthority('portal:message:list') or hasAuthority('portal:message:receipt')")
    public PageResult<MessageReceiptDTO> receipts(@RequestBody(required = false) MessageReceiptsQueryCmd cmd) {
        if (cmd == null || cmd.messageId() == null || cmd.messageId() <= 0) {
            throw new BusinessException(PortalErrorCode.MESSAGE_NOT_FOUND);
        }
        return messageService.getReceipts(currentUserId(), cmd.messageId(), cmd.pageNum(), cmd.pageSize());
    }

    private long currentUserId() {
        return tenantCtxProvider.current()
                .orElseThrow(() -> new BusinessException(PortalErrorCode.MESSAGE_ACCESS_DENIED)).userId();
    }

    private long requireId(MessageIdCmd cmd) {
        if (cmd == null || cmd.id() == null || cmd.id() <= 0) {
            throw new BusinessException(PortalErrorCode.MESSAGE_NOT_FOUND);
        }
        return cmd.id();
    }
}

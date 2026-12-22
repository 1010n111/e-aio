package com.eaio.platform.application.file;

import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.port.OrgContextPort;
import com.eaio.platform.domain.file.FileMetaFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class FileAccessGuard {

    private static final Logger log = LoggerFactory.getLogger(FileAccessGuard.class);

    private final ObjectProvider<OrgContextPort> orgContextPort;

    public FileAccessGuard(ObjectProvider<OrgContextPort> orgContextPort) {
        this.orgContextPort = orgContextPort;
    }

    public Long currentOperatorId() {
        return currentContext().map(OrgContextPort.OrgContext::userId).orElse(null);
    }

    public Long currentOrgId() {
        return currentContext().map(OrgContextPort.OrgContext::orgId).orElse(null);
    }

    public void requireVisible(FileMetaFile file, String permission) {
        if (canSee(file, permission)) {
            return;
        }
        throw new BusinessException(PlatformErrorCode.FILE_ACCESS_DENIED,
                "无权访问该文件：fileId=" + file.getId());
    }

    public boolean canSee(FileMetaFile file, String permission) {
        if (file == null) {
            return false;
        }
        Optional<OrgContextPort.OrgContext> context = currentContext();
        if (context.isEmpty()) {
            Long uploader = file.getUploaderId();
            return (uploader != null && uploader.equals(currentOperatorId())) || hasAuthority(permission);
        }
        long operatorId = context.get().userId();
        if (file.getUploaderId() != null && file.getUploaderId() == operatorId) {
            return true;
        }
        long orgId = context.get().orgId();
        long fileOrgId = file.getUploaderOrgId() == null ? 0L : file.getUploaderOrgId();
        if (orgId > 0L && fileOrgId > 0L && orgId == fileOrgId) {
            return true;
        }
        return hasAuthority(permission);
    }

    private static boolean hasAuthority(String permission) {
        if (permission == null || permission.isBlank()) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (permission.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private Optional<OrgContextPort.OrgContext> currentContext() {
        OrgContextPort port = orgContextPort.getIfAvailable();
        if (port == null) {
            return Optional.empty();
        }
        try {
            return port.current();
        } catch (RuntimeException e) {
            log.error("读取组织上下文失败，按无上下文处理（只允许本人访问）", e);
            return Optional.empty();
        }
    }
}

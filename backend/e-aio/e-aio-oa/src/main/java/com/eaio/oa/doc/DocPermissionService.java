package com.eaio.oa.doc;

import java.util.List;
import java.util.Objects;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.oa.api.OaErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DocPermissionService {

    public enum Level {
        NONE(0),
        READ(1),
        WRITE(2),
        MANAGE(3);

        private final int rank;

        Level(int rank) {
            this.rank = rank;
        }

        public boolean atLeast(Level other) {
            return this.rank >= other.rank;
        }

        public static Level of(String permission) {
            if ("READ".equals(permission)) {
                return READ;
            }
            if ("WRITE".equals(permission)) {
                return WRITE;
            }
            if ("MANAGE".equals(permission)) {
                return MANAGE;
            }
            return NONE;
        }
    }

    private final DocPermissionMapper permissionMapper;
    private final UserApi userApi;
    private final OrgApi orgApi;

    public DocPermissionService(DocPermissionMapper permissionMapper, UserApi userApi, OrgApi orgApi) {
        this.permissionMapper = permissionMapper;
        this.userApi = userApi;
        this.orgApi = orgApi;
    }

    public Level resolve(Doc doc, long userId, Long orgId) {
        if (doc.getOwnerId() != null && doc.getOwnerId() == userId) {
            return Level.MANAGE;
        }
        long effectiveOrg = orgId == null ? 0L : orgId;
        List<DocPermission> rows = permissionMapper.selectList(new LambdaQueryWrapper<DocPermission>()
                .eq(DocPermission::getDocId, doc.getId())
                .and(wrapper -> wrapper
                        .eq(DocPermission::getSubjectType, "USER")
                        .eq(DocPermission::getSubjectId, userId)
                        .or()
                        .eq(DocPermission::getSubjectType, "ORG")
                        .eq(DocPermission::getSubjectId, effectiveOrg)));
        Level best = Level.NONE;
        for (DocPermission row : rows) {
            if (row.getSubjectId() == null) {
                continue;
            }
            if ("USER".equals(row.getSubjectType()) && row.getSubjectId() == userId) {
                best = max(best, Level.of(row.getPermission()));
            } else if ("ORG".equals(row.getSubjectType()) && row.getSubjectId() == effectiveOrg) {
                best = max(best, Level.of(row.getPermission()));
            }
        }
        if (best == Level.NONE && "ORG".equals(doc.getVisibility())
                && effectiveOrg == (doc.getOrgId() == null ? 0L : doc.getOrgId())) {
            best = Level.READ;
        }
        return best;
    }

    public boolean canRead(Doc doc, long userId, Long orgId) {
        return resolve(doc, userId, orgId).atLeast(Level.READ);
    }

    public boolean canWrite(Doc doc, long userId, Long orgId) {
        return resolve(doc, userId, orgId).atLeast(Level.WRITE);
    }

    public boolean canManage(Doc doc, long userId, Long orgId) {
        return resolve(doc, userId, orgId).atLeast(Level.MANAGE);
    }

    public void requireRead(Doc doc, long userId, Long orgId) {
        if (!canRead(doc, userId, orgId)) {
            throw new BusinessException(OaErrorCode.DOC_ACCESS_DENIED);
        }
    }

    public void requireWrite(Doc doc, long userId, Long orgId) {
        if (!canWrite(doc, userId, orgId)) {
            throw new BusinessException(OaErrorCode.DOC_ACCESS_DENIED);
        }
    }

    public void requireManage(Doc doc, long userId, Long orgId) {
        if (!canManage(doc, userId, orgId)) {
            throw new BusinessException(OaErrorCode.DOC_ACCESS_DENIED);
        }
    }

    public Long effectiveOrgId(long userId, Long contextOrgId) {
        if (contextOrgId != null && contextOrgId > 0) {
            return contextOrgId;
        }
        try {
            long primary = primaryOrgId(userId);
            return primary > 0 ? primary : contextOrgId;
        } catch (RuntimeException ex) {
            return contextOrgId;
        }
    }

    public long primaryOrgId(long userId) {
        List<UserOrgDTO> orgs = userApi.get(userId).map(UserDTO::orgs).orElse(List.of());
        return orgs.stream()
                .filter(org -> Boolean.TRUE.equals(org.primaryOrg()))
                .map(UserOrgDTO::orgId)
                .filter(Objects::nonNull)
                .findFirst()
                .orElseGet(() -> orgs.stream()
                        .map(UserOrgDTO::orgId)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(0L));
    }

    public String subjectName(String subjectType, Long subjectId) {
        if (subjectId == null) {
            return null;
        }
        if ("USER".equals(subjectType)) {
            return userApi.batchGet(List.of(subjectId)).stream()
                    .findFirst()
                    .map(DocPermissionService::displayName)
                    .orElse(null);
        }
        if ("ORG".equals(subjectType)) {
            return orgApi.get(subjectId).map(OrgNodeDTO::name).orElse(null);
        }
        return null;
    }

    public static String displayName(UserBriefDTO user) {
        if (user == null) {
            return null;
        }
        if (user.realName() != null && !user.realName().isBlank()) {
            return user.realName();
        }
        if (user.nickname() != null && !user.nickname().isBlank()) {
            return user.nickname();
        }
        return user.username();
    }

    private static Level max(Level a, Level b) {
        return a.atLeast(b) ? a : b;
    }
}

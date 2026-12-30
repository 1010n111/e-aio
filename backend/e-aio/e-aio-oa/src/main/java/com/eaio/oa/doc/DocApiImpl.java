package com.eaio.oa.doc;

import java.util.List;
import java.util.Optional;

import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.DocApi;
import com.eaio.oa.api.dto.DocDTO;
import com.eaio.oa.api.dto.DocQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DocApiImpl implements DocApi {

    private final DocService docService;
    private final DocMapper docMapper;
    private final DocVersionMapper versionMapper;
    private final DocPermissionService permissionService;
    private final TenantCtxProvider tenantCtxProvider;

    public DocApiImpl(DocService docService, DocMapper docMapper, DocVersionMapper versionMapper,
            DocPermissionService permissionService, TenantCtxProvider tenantCtxProvider) {
        this.docService = docService;
        this.docMapper = docMapper;
        this.versionMapper = versionMapper;
        this.permissionService = permissionService;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Override
    public Optional<DocDTO> getDoc(long docId) {
        return tenantCtxProvider.current().flatMap(ctx -> {
            try {
                Long orgId = permissionService.effectiveOrgId(ctx.userId(), ctx.orgId());
                return Optional.of(docService.getVisibleForApi(docId, ctx.userId(), orgId));
            } catch (BusinessException ex) {
                return Optional.empty();
            }
        });
    }

    @Override
    public PageResult<DocDTO> getDocs(DocQuery query) {
        Optional<TenantContext> context = tenantCtxProvider.current();
        if (context.isEmpty()) {
            return PageResult.empty(query == null || query.pageNum() <= 0 ? 1 : query.pageNum(),
                    query == null || query.pageSize() <= 0 ? 10 : query.pageSize());
        }
        return docService.page(query);
    }

    @Override
    public boolean canRead(long docId, long userId) {
        Doc doc = docMapper.selectByIdIncludeDeleted(docId);
        if (doc == null || Boolean.TRUE.equals(doc.getDeleted()) || "DELETED".equals(doc.getStatus())) {
            return false;
        }
        long orgId = permissionService.primaryOrgId(userId);
        return permissionService.canRead(doc, userId, orgId);
    }

    @Override
    public List<Long> getFileIds(long docId) {
        return versionMapper.selectByDocIdDesc(docId).stream()
                .map(DocVersion::getFileId)
                .distinct()
                .toList();
    }
}

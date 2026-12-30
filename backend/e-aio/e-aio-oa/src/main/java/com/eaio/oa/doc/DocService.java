package com.eaio.oa.doc;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.DocDTO;
import com.eaio.oa.api.dto.DocGrantCmd;
import com.eaio.oa.api.dto.DocPermissionDTO;
import com.eaio.oa.api.dto.DocQuery;
import com.eaio.oa.api.dto.DocRestoreCmd;
import com.eaio.oa.api.dto.DocRevokeCmd;
import com.eaio.oa.api.dto.DocUpdateCmd;
import com.eaio.oa.api.dto.DocVersionDTO;
import com.eaio.oa.api.dto.OaIdCmd;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DocService {

    public static final String VISIBILITY_PRIVATE = "PRIVATE";
    public static final String VISIBILITY_ORG = "ORG";
    public static final String VISIBILITY_SHARED = "SHARED";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DELETED = "DELETED";
    public static final String BIZ_TYPE = "oa:doc";
    public static final int DOWNLOAD_EXPIRE_SECONDS = 300;

    private static final String EXISTS_PERMISSION_SQL =
            "EXISTS (SELECT 1 FROM eaio_oa.doc_permission p WHERE p.doc_id = eaio_oa.doc.id "
                    + "AND p.deleted = FALSE AND ((p.subject_type = 'USER' AND p.subject_id = {0}) "
                    + "OR (p.subject_type = 'ORG' AND p.subject_id = {1})))";

    private final DocMapper docMapper;
    private final DocVersionMapper versionMapper;
    private final DocPermissionMapper permissionMapper;
    private final DocPermissionService permissionService;
    private final DocVersionService versionService;
    private final FileApi fileApi;
    private final UserApi userApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final OaProperties properties;
    private final OaAuditSupport auditSupport;
    private final IdGenerator idGenerator;

    public DocService(DocMapper docMapper, DocVersionMapper versionMapper, DocPermissionMapper permissionMapper,
            DocPermissionService permissionService, DocVersionService versionService, FileApi fileApi,
            UserApi userApi, TenantCtxProvider tenantCtxProvider, OaProperties properties,
            OaAuditSupport auditSupport, IdGenerator idGenerator) {
        this.docMapper = docMapper;
        this.versionMapper = versionMapper;
        this.permissionMapper = permissionMapper;
        this.permissionService = permissionService;
        this.versionService = versionService;
        this.fileApi = fileApi;
        this.userApi = userApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.properties = properties;
        this.auditSupport = auditSupport;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public DocDTO create(MultipartFile file, String name, String summary, String visibility, String tags) {
        TenantContext ctx = currentContext();
        long userId = ctx.userId();
        Long orgId = ctx.orgId();
        validateFile(file);
        String docName = normalizeName(name);
        String docVisibility = normalizeVisibility(visibility);
        List<String> tagList = parseTags(tags);
        if (ownerNameExists(userId, docName, null)) {
            throw new BusinessException(OaErrorCode.DOC_NAME_DUPLICATE);
        }
        long docId = idGenerator.nextId();
        FileDTO uploaded = uploadFile(file, docId);
        Instant now = Instant.now();
        Doc doc = new Doc();
        doc.setId(docId);
        doc.setName(docName);
        doc.setFolderId(0L);
        doc.setOwnerId(userId);
        doc.setOrgId(orgId == null ? 0L : orgId);
        doc.setVisibility(docVisibility);
        doc.setSummary(truncate(summary, 1024));
        doc.setTags(JsonUtils.toJson(tagList));
        doc.setStatus(STATUS_ACTIVE);
        doc.setCreatedAt(now);
        doc.setCreatedBy(userId);
        doc.setUpdatedAt(now);
        doc.setUpdatedBy(userId);
        doc.setVersion(0);
        doc.setDeleted(false);
        try {
            docMapper.insert(doc);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(OaErrorCode.DOC_NAME_DUPLICATE, ex);
        }
        versionService.appendVersion(doc, uploaded.id(), uploaded.sizeBytes(), uploaded.sha256(), null,
                userId, orgId, docName);
        bindFile(docId, uploaded.id());
        auditSupport.record(userId, orgId, "DOC", docId, AuditAction.CREATE, "创建文档",
                Map.of("name", docName, "fileId", uploaded.id()));
        return get(new OaIdCmd(docId));
    }

    @Transactional
    public DocDTO update(DocUpdateCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForWrite(cmd.id(), ctx);
        if (cmd.name() != null) {
            String docName = normalizeName(cmd.name());
            if (ownerNameExists(doc.getOwnerId(), docName, doc.getId())) {
                throw new BusinessException(OaErrorCode.DOC_NAME_DUPLICATE);
            }
            doc.setName(docName);
        }
        if (cmd.summary() != null) {
            doc.setSummary(truncate(cmd.summary(), 1024));
        }
        if (cmd.visibility() != null) {
            doc.setVisibility(normalizeVisibility(cmd.visibility()));
        }
        if (cmd.tags() != null) {
            doc.setTags(JsonUtils.toJson(cmd.tags().stream().filter(Objects::nonNull).map(String::trim)
                    .filter(value -> !value.isEmpty()).distinct().limit(20).toList()));
        }
        doc.setUpdatedAt(Instant.now());
        doc.setUpdatedBy(ctx.userId());
        int rows = docMapper.updateById(doc);
        if (rows == 0) {
            throw new BusinessException(OaErrorCode.DOC_VERSION_CONFLICT);
        }
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.UPDATE, "更新文档",
                Map.of("name", doc.getName()));
        return get(new OaIdCmd(doc.getId()));
    }

    @Transactional
    public void delete(OaIdCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForManage(cmd.id(), ctx);
        int rows = docMapper.softDelete(doc.getId(), ctx.userId(), Instant.now());
        if (rows == 0) {
            throw new BusinessException(OaErrorCode.DOC_STATUS_INVALID);
        }
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.DELETE, "删除文档",
                Map.of("name", doc.getName()));
    }

    @Transactional
    public DocDTO uploadVersion(Long id, String comment, MultipartFile file) {
        if (id == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForWrite(id, ctx);
        validateFile(file);
        FileDTO uploaded = uploadFile(file, id);
        versionService.appendVersion(doc, uploaded.id(), uploaded.sizeBytes(), uploaded.sha256(),
                truncate(comment, 512), ctx.userId(), ctx.orgId(), doc.getName());
        bindFile(id, uploaded.id());
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", id, AuditAction.UPDATE, "上传文档新版本",
                Map.of("fileId", uploaded.id()));
        return get(new OaIdCmd(id));
    }

    @Transactional
    public DocDTO restoreVersion(DocRestoreCmd cmd) {
        if (cmd == null || cmd.docId() == null || cmd.versionId() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForWrite(cmd.docId(), ctx);
        DocVersion target = versionMapper.selectById(cmd.versionId());
        if (target == null || !cmd.docId().equals(target.getDocId())) {
            throw new BusinessException(OaErrorCode.DOC_VERSION_NOT_FOUND);
        }
        versionService.restoreVersion(doc, target, ctx.userId(), ctx.orgId());
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.UPDATE, "恢复文档版本",
                Map.of("versionId", target.getId(), "versionNo", target.getVersionNo()));
        return get(new OaIdCmd(doc.getId()));
    }

    @Transactional(readOnly = true)
    public List<DocVersionDTO> getVersions(OaIdCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForRead(cmd.id(), ctx);
        return toVersionDtos(versionService.listVersions(doc.getId()));
    }

    @Transactional
    public void grant(DocGrantCmd cmd) {
        if (cmd == null || cmd.docId() == null || cmd.subjectId() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        if (!Set.of("USER", "ORG", "ROLE").contains(cmd.subjectType())
                || !Set.of("READ", "WRITE", "MANAGE").contains(cmd.permission())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForManage(cmd.docId(), ctx);
        DocPermission existing = permissionMapper.selectOne(new LambdaQueryWrapper<DocPermission>()
                .eq(DocPermission::getDocId, cmd.docId())
                .eq(DocPermission::getSubjectType, cmd.subjectType())
                .eq(DocPermission::getSubjectId, cmd.subjectId())
                .eq(DocPermission::getPermission, cmd.permission()));
        if (existing != null) {
            throw new BusinessException(OaErrorCode.DOC_PERMISSION_DUPLICATE);
        }
        Instant now = Instant.now();
        DocPermission permission = new DocPermission();
        permission.setId(idGenerator.nextId());
        permission.setDocId(cmd.docId());
        permission.setSubjectType(cmd.subjectType());
        permission.setSubjectId(cmd.subjectId());
        permission.setPermission(cmd.permission());
        permission.setGrantedBy(ctx.userId());
        permission.setCreatedAt(now);
        permission.setCreatedBy(ctx.userId());
        permission.setUpdatedAt(now);
        permission.setUpdatedBy(ctx.userId());
        permission.setVersion(0);
        permission.setDeleted(false);
        try {
            permissionMapper.insert(permission);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(OaErrorCode.DOC_PERMISSION_DUPLICATE, ex);
        }
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.GRANT, "授予文档权限",
                Map.of("subjectType", cmd.subjectType(), "subjectId", cmd.subjectId(),
                        "permission", cmd.permission()));
    }

    @Transactional
    public void revoke(DocRevokeCmd cmd) {
        if (cmd == null || cmd.docId() == null || cmd.subjectId() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        if (!Set.of("USER", "ORG", "ROLE").contains(cmd.subjectType())
                || !Set.of("READ", "WRITE", "MANAGE").contains(cmd.permission())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForManage(cmd.docId(), ctx);
        permissionMapper.delete(new LambdaQueryWrapper<DocPermission>()
                .eq(DocPermission::getDocId, cmd.docId())
                .eq(DocPermission::getSubjectType, cmd.subjectType())
                .eq(DocPermission::getSubjectId, cmd.subjectId())
                .eq(DocPermission::getPermission, cmd.permission()));
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.REVOKE, "撤销文档权限",
                Map.of("subjectType", cmd.subjectType(), "subjectId", cmd.subjectId(),
                        "permission", cmd.permission()));
    }

    @Transactional(readOnly = true)
    public List<DocPermissionDTO> getPermissions(OaIdCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForManage(cmd.id(), ctx);
        return toPermissionDtos(doc.getId());
    }

    @Transactional(readOnly = true)
    public String download(OaIdCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForRead(cmd.id(), ctx);
        if (doc.getFileId() == null) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
        }
        FileUrlDTO url;
        try {
            url = fileApi.getUrl(doc.getFileId(), DOWNLOAD_EXPIRE_SECONDS);
        } catch (RuntimeException ex) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED, ex);
        }
        if (url == null || url.url() == null || url.url().isBlank()) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
        }
        auditSupport.record(ctx.userId(), ctx.orgId(), "DOC", doc.getId(), AuditAction.READ, "下载文档",
                Map.of("fileId", doc.getFileId()));
        return url.url();
    }

    @Transactional(readOnly = true)
    public DocDTO get(OaIdCmd cmd) {
        if (cmd == null || cmd.id() == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING);
        }
        TenantContext ctx = currentContext();
        Doc doc = loadForRead(cmd.id(), ctx);
        return toDocDtos(List.of(doc), true).get(0);
    }

    @Transactional(readOnly = true)
    public PageResult<DocDTO> page(DocQuery query) {
        TenantContext ctx = currentContext();
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 100);
        String keyword = query == null ? null : trimToNull(query.keyword());
        String visibility = query == null ? null : trimToNull(query.visibility());
        String status = query == null ? null : trimToNull(query.status());
        List<Doc> all;
        if (STATUS_DELETED.equalsIgnoreCase(status)) {
            all = new ArrayList<>(docMapper.selectDeletedByOwner(ctx.userId()));
            if (keyword != null) {
                all.removeIf(doc -> !containsKeyword(doc.getName(), keyword)
                        && !containsKeyword(doc.getSummary(), keyword));
            }
            if (visibility != null) {
                all.removeIf(doc -> !visibility.equals(doc.getVisibility()));
            }
        } else {
            LambdaQueryWrapper<Doc> wrapper = new LambdaQueryWrapper<>();
            if (status != null) {
                wrapper.eq(Doc::getStatus, status);
            }
            if (visibility != null) {
                wrapper.eq(Doc::getVisibility, visibility);
            }
            if (keyword != null) {
                String like = "%" + escapeLike(keyword) + "%";
                wrapper.and(outer -> outer.apply("name LIKE {0} ESCAPE '\\'", like)
                        .or().apply("summary LIKE {0} ESCAPE '\\'", like));
            }
            long effectiveOrg = ctx.orgId() == null ? 0L : ctx.orgId();
            wrapper.and(outer -> outer.eq(Doc::getOwnerId, ctx.userId())
                    .or().apply(EXISTS_PERMISSION_SQL, ctx.userId(), effectiveOrg)
                    .or(org -> org.eq(Doc::getVisibility, VISIBILITY_ORG)
                            .eq(Doc::getOrgId, effectiveOrg)));
            wrapper.orderByDesc(Doc::getUpdatedAt).orderByDesc(Doc::getId);
            all = docMapper.selectList(wrapper);
        }
        long total = all.size();
        int from = Math.min((pageNum - 1) * pageSize, (int) total);
        int to = Math.min(from + pageSize, (int) total);
        List<DocDTO> records = toDocDtos(all.subList(from, to), false);
        return PageResult.from(pageNum, pageSize, total, records);
    }

    @Transactional(readOnly = true)
    public DocDTO getVisibleForApi(long docId, long userId, Long orgId) {
        Doc doc = loadExisting(docId);
        permissionService.requireRead(doc, userId, orgId);
        if (Boolean.TRUE.equals(doc.getDeleted()) || STATUS_DELETED.equals(doc.getStatus())) {
            throw new BusinessException(OaErrorCode.DOC_STATUS_INVALID);
        }
        return toDocDtos(List.of(doc), true).get(0);
    }

    private Doc loadExisting(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.DOC_NOT_FOUND);
        }
        Doc doc = docMapper.selectByIdIncludeDeleted(id);
        if (doc == null) {
            throw new BusinessException(OaErrorCode.DOC_NOT_FOUND);
        }
        return doc;
    }

    private Doc loadForRead(Long id, TenantContext ctx) {
        Doc doc = id == null ? null : docMapper.selectByIdIncludeDeleted(id);
        if (doc == null) {
            throw new BusinessException(OaErrorCode.DOC_ACCESS_DENIED);
        }
        permissionService.requireRead(doc, ctx.userId(), ctx.orgId());
        if (Boolean.TRUE.equals(doc.getDeleted()) || STATUS_DELETED.equals(doc.getStatus())) {
            throw new BusinessException(OaErrorCode.DOC_STATUS_INVALID);
        }
        return doc;
    }

    private Doc loadForWrite(Long id, TenantContext ctx) {
        Doc doc = loadExisting(id);
        permissionService.requireWrite(doc, ctx.userId(), ctx.orgId());
        if (Boolean.TRUE.equals(doc.getDeleted()) || STATUS_DELETED.equals(doc.getStatus())) {
            throw new BusinessException(OaErrorCode.DOC_STATUS_INVALID);
        }
        return doc;
    }

    private Doc loadForManage(Long id, TenantContext ctx) {
        Doc doc = loadExisting(id);
        permissionService.requireManage(doc, ctx.userId(), ctx.orgId());
        if (Boolean.TRUE.equals(doc.getDeleted()) || STATUS_DELETED.equals(doc.getStatus())) {
            throw new BusinessException(OaErrorCode.DOC_STATUS_INVALID);
        }
        return doc;
    }

    private TenantContext currentContext() {
        TenantContext ctx = tenantCtxProvider.current()
                .orElseThrow(() -> new BusinessException(OaErrorCode.DOC_ACCESS_DENIED));
        Long effectiveOrg = permissionService.effectiveOrgId(ctx.userId(), ctx.orgId());
        if (Objects.equals(effectiveOrg, ctx.orgId())) {
            return ctx;
        }
        return new TenantContext(ctx.userId(), ctx.username(), effectiveOrg, ctx.orgPath(),
                ctx.superAdmin(), ctx.sessionId(), ctx.permissionsVersion());
    }

    private boolean ownerNameExists(long ownerId, String name, Long excludeId) {
        LambdaQueryWrapper<Doc> wrapper = new LambdaQueryWrapper<Doc>()
                .eq(Doc::getOwnerId, ownerId)
                .eq(Doc::getName, name);
        if (excludeId != null) {
            wrapper.ne(Doc::getId, excludeId);
        }
        Long count = docMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    private FileDTO uploadFile(MultipartFile file, long docId) {
        try {
            FileDTO uploaded = fileApi.upload(new FileUploadCmd(file.getOriginalFilename(),
                    file.getContentType(), file.getSize(), file.getInputStream(), BIZ_TYPE, docId));
            if (uploaded == null || uploaded.id() <= 0) {
                throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
            }
            return uploaded;
        } catch (BusinessException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED, ex);
        }
    }

    private void bindFile(long docId, long fileId) {
        try {
            fileApi.bind(BIZ_TYPE, docId, List.of(fileId));
        } catch (RuntimeException ex) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED, ex);
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
        }
        String extension = extensionOf(file.getOriginalFilename());
        Set<String> allowed = Arrays.stream(properties.getDoc().getAllowedExtensions().split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (extension.isEmpty() || !allowed.contains(extension)) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
        }
        long maxBytes = properties.getDoc().getMaxFileSizeMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BusinessException(OaErrorCode.DOC_FILE_BIND_FAILED);
        }
    }

    private static String extensionOf(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(OaErrorCode.DOC_NAME_DUPLICATE, "文档名不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 256) {
            throw new BusinessException(OaErrorCode.DOC_NAME_DUPLICATE, "文档名长度不能超过256");
        }
        return trimmed;
    }

    private static String normalizeVisibility(String visibility) {
        if (visibility == null || visibility.isBlank()) {
            return VISIBILITY_PRIVATE;
        }
        String normalized = visibility.trim().toUpperCase(Locale.ROOT);
        if (!Set.of(VISIBILITY_PRIVATE, VISIBILITY_ORG, VISIBILITY_SHARED).contains(normalized)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文档可见性非法");
        }
        return normalized;
    }

    private static List<String> parseTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .limit(20)
                .toList();
    }

    private static List<String> readTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JsonUtils.toList(json, String.class);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean containsKeyword(String text, String keyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    public static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private List<DocDTO> toDocDtos(List<Doc> docs, boolean withPermissions) {
        if (docs.isEmpty()) {
            return List.of();
        }
        Set<Long> ownerIds = docs.stream().map(Doc::getOwnerId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ownerNames = new LinkedHashMap<>();
        if (!ownerIds.isEmpty()) {
            for (UserBriefDTO user : userApi.batchGet(ownerIds)) {
                ownerNames.put(user.id(), DocPermissionService.displayName(user));
            }
        }
        Set<Long> versionIds = docs.stream().map(Doc::getCurrentVersionId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Integer> versionNos = new LinkedHashMap<>();
        if (!versionIds.isEmpty()) {
            for (DocVersion version : versionMapper.selectBatchIds(versionIds)) {
                versionNos.put(version.getId(), version.getVersionNo());
            }
        }
        List<DocDTO> result = new ArrayList<>(docs.size());
        for (Doc doc : docs) {
            result.add(new DocDTO(doc.getId(), doc.getName(), doc.getOwnerId(), ownerNames.get(doc.getOwnerId()),
                    doc.getFileId(), doc.getCurrentVersionId(), versionNos.get(doc.getCurrentVersionId()),
                    doc.getVisibility(), doc.getSummary(), readTags(doc.getTags()), doc.getStatus(),
                    doc.getUpdatedAt(), withPermissions ? toPermissionDtos(doc.getId()) : List.of()));
        }
        return result;
    }

    private List<DocPermissionDTO> toPermissionDtos(Long docId) {
        List<DocPermission> rows = permissionMapper.selectList(new LambdaQueryWrapper<DocPermission>()
                .eq(DocPermission::getDocId, docId)
                .orderByAsc(DocPermission::getCreatedAt)
                .orderByAsc(DocPermission::getId));
        List<DocPermissionDTO> result = new ArrayList<>(rows.size());
        for (DocPermission row : rows) {
            result.add(new DocPermissionDTO(row.getId(), row.getSubjectType(), row.getSubjectId(),
                    permissionService.subjectName(row.getSubjectType(), row.getSubjectId()),
                    row.getPermission(), row.getGrantedBy(), row.getCreatedAt()));
        }
        return result;
    }

    private List<DocVersionDTO> toVersionDtos(List<DocVersion> versions) {
        if (versions.isEmpty()) {
            return List.of();
        }
        Set<Long> uploaderIds = versions.stream().map(DocVersion::getUploadedBy).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> uploaderNames = new LinkedHashMap<>();
        if (!uploaderIds.isEmpty()) {
            for (UserBriefDTO user : userApi.batchGet(uploaderIds)) {
                uploaderNames.put(user.id(), DocPermissionService.displayName(user));
            }
        }
        List<DocVersionDTO> result = new ArrayList<>(versions.size());
        for (DocVersion version : versions) {
            result.add(new DocVersionDTO(version.getId(), version.getDocId(), version.getVersionNo(),
                    version.getFileId(), version.getSize() == null ? 0L : version.getSize(),
                    version.getChecksum(), version.getComment(), version.getUploadedBy(),
                    uploaderNames.get(version.getUploadedBy()), version.getCreatedAt()));
        }
        return result;
    }
}

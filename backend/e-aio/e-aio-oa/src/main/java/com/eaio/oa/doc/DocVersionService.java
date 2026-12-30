package com.eaio.oa.doc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.events.DocUploadedEvent;
import com.eaio.oa.event.OutboxAppender;
import com.eaio.oa.support.OaProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DocVersionService {

    private final DocMapper docMapper;
    private final DocVersionMapper versionMapper;
    private final OutboxAppender outboxAppender;
    private final IdGenerator idGenerator;
    private final OaProperties properties;

    public DocVersionService(DocMapper docMapper, DocVersionMapper versionMapper,
            OutboxAppender outboxAppender, IdGenerator idGenerator, OaProperties properties) {
        this.docMapper = docMapper;
        this.versionMapper = versionMapper;
        this.outboxAppender = outboxAppender;
        this.idGenerator = idGenerator;
        this.properties = properties;
    }

    @Transactional
    public DocVersion appendVersion(Doc doc, Long fileId, long size, String checksum, String comment,
            long operatorId, Long orgId, String eventName) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            Doc fresh = docMapper.selectById(doc.getId());
            if (fresh == null) {
                throw new BusinessException(OaErrorCode.DOC_NOT_FOUND);
            }
            int nextVersionNo = versionMapper.selectMaxVersionNo(doc.getId()) + 1;
            DocVersion version = new DocVersion();
            version.setId(idGenerator.nextId());
            version.setDocId(doc.getId());
            version.setVersionNo(nextVersionNo);
            version.setFileId(fileId);
            version.setSize(size);
            version.setChecksum(checksum);
            version.setComment(comment);
            version.setUploadedBy(operatorId);
            version.setCreatedAt(Instant.now());
            version.setDeleted(false);
            try {
                versionMapper.insert(version);
            } catch (DuplicateKeyException ex) {
                if (attempt == 2) {
                    throw new BusinessException(OaErrorCode.DOC_VERSION_CONFLICT, ex);
                }
                continue;
            }
            Instant now = Instant.now();
            fresh.setFileId(fileId);
            fresh.setCurrentVersionId(version.getId());
            fresh.setUpdatedAt(now);
            fresh.setUpdatedBy(operatorId);
            int updated = docMapper.updateById(fresh);
            if (updated == 0) {
                versionMapper.deleteById(version.getId());
                if (attempt == 2) {
                    throw new BusinessException(OaErrorCode.DOC_VERSION_CONFLICT);
                }
                continue;
            }
            Long effectiveOrg = orgId == null ? 0L : orgId;
            outboxAppender.append(new DocUploadedEvent(UUID.randomUUID().toString(), fresh.getId(), fileId,
                    eventName, effectiveOrg, operatorId, nextVersionNo, now));
            trimVersions(fresh.getId());
            return version;
        }
        throw new BusinessException(OaErrorCode.DOC_VERSION_CONFLICT);
    }

    @Transactional
    public DocVersion restoreVersion(Doc doc, DocVersion target, long operatorId, Long orgId) {
        String comment = "恢复自 v" + target.getVersionNo();
        return appendVersion(doc, target.getFileId(), target.getSize() == null ? 0L : target.getSize(),
                target.getChecksum(), comment, operatorId, orgId, doc.getName());
    }

    public List<DocVersion> listVersions(Long docId) {
        return versionMapper.selectByDocIdDesc(docId);
    }

    private void trimVersions(Long docId) {
        int keep = Math.max(1, properties.getDoc().getMaxVersions());
        Long count = versionMapper.selectCount(new LambdaQueryWrapper<DocVersion>()
                .eq(DocVersion::getDocId, docId));
        if (count != null && count > keep) {
            versionMapper.deleteOldestBeyond(docId, keep);
        }
    }
}

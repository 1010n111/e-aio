package com.eaio.audit.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_audit.audit_archive")
public class ArchiveEntity {
    @TableId(type = IdType.INPUT)
    private Long id;
    private String chainKey;
    private Instant fromTime;
    private Instant toTime;
    private Long fromSeq;
    private Long toSeq;
    private Long rowCount;
    private String objectKey;
    private Long fileId;
    private String checksum;
    private String compression;
    private String status;
    private String failReason;
    private Long rootId;
    private Instant detachedAt;
    private Instant droppedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

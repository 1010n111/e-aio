package com.eaio.oa.doc;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName("eaio_oa.doc_permission")
public class DocPermission {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long docId;
    private String subjectType;
    private Long subjectId;
    private String permission;
    private Long grantedBy;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}

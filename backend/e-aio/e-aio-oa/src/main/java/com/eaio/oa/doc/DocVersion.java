package com.eaio.oa.doc;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_oa.doc_version")
public class DocVersion {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long docId;
    private Integer versionNo;
    private Long fileId;
    private Long size;
    private String checksum;
    private String comment;
    private Long uploadedBy;
    private Instant createdAt;
    @TableLogic
    private Boolean deleted;
}

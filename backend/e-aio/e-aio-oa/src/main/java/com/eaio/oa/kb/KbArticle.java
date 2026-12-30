package com.eaio.oa.kb;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.oa.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_oa.kb_article", autoResultMap = true)
public class KbArticle {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long kbId;
    private Long categoryId;
    private String title;
    private String content;
    private String contentFormat;
    private String status;
    private Long authorId;
    private Instant publishedAt;
    private Long viewCount;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String tags;
    private Boolean searchIndexed;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}

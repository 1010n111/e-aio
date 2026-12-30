package com.eaio.oa.kb;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName("eaio_oa.kb_category")
public class KbCategory {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long kbId;
    private Long parentId;
    private String name;
    private Integer sortOrder;
    private String path;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}

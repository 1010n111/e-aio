package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.role")
public class Role {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private Long parentId;
    private String inheritMode;
    private Boolean isTemplate;
    private Long orgScopeId;
    private String roleType;
    private Integer sortOrder;
    private String status;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.data_scope_resource")
public class DataScopeResource {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String resourceCode;
    private String tableName;
    private String orgColumn;
    private String ownerColumn;
    private String deptColumn;
    private String maxScope;
    private Boolean enabled;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;
import java.time.LocalDate;

@Data
@TableName("eaio_iam.org_node")
public class OrgNode {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private String shortName;
    private String nodeType;
    private Long parentId;
    private String path;
    private Integer level;
    private Integer sortOrder;
    private String lifecycle;
    private Long managerUserId;
    private String costCenter;
    private LocalDate startDate;
    private LocalDate endDate;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

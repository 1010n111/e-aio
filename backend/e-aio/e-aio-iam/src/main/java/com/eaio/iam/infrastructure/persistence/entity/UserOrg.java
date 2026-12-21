package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;
import java.time.LocalDate;

@Data
@TableName("eaio_iam.user_org")
public class UserOrg {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private Long orgId;
    private Long positionId;
    private Boolean isPrimary;
    private String status;
    private LocalDate startDate;
    private LocalDate endDate;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.sod_exemption")
public class SodExemption {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long ruleId;
    private Long userId;
    private String reason;
    private Long approvedBy;
    private Instant validFrom;
    private Instant validTo;
    private String status;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

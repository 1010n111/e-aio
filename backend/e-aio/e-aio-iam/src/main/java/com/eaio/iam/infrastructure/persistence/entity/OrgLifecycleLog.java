package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.org_lifecycle_log")
public class OrgLifecycleLog {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long nodeId;
    private String fromState;
    private String toState;
    private String reason;
    private Integer affectedUserCount;
    private Long handoverToOrgId;
    private Long operatorId;
    private Instant createdAt;
}

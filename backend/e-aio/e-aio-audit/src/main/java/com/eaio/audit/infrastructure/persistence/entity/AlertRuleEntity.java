package com.eaio.audit.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_audit.audit_alert_rule")
public class AlertRuleEntity {
    @TableId(type = IdType.INPUT)
    private Long id;
    private String ruleCode;
    private String ruleName;
    private Boolean enabled;
    private Integer level;
    private String scope;
    private String matchExpr;
    private Integer windowSeconds;
    private Integer threshold;
    private String notifyChannel;
    private String notifyTarget;
    private Boolean builtin;
    private String remark;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    @TableLogic
    private Boolean deleted;
}

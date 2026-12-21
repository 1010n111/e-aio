package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.mfa_recovery_code")
public class MfaRecoveryCode {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private String codeHash;
    private Instant usedAt;
    private Instant createdAt;
    private Long createdBy;
}

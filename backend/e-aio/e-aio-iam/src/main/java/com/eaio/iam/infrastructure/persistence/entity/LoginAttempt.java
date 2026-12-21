package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.login_attempt")
public class LoginAttempt {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String username;
    private Long userId;
    private Long orgId;
    private String result;
    private String reason;
    private String ip;
    private String userAgent;
    private String traceId;
    private Instant createdAt;
}

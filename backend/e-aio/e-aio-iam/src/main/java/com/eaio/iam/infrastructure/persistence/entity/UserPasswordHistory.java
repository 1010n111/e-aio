package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.user_password_history")
public class UserPasswordHistory {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private String passwordHash;
    private Instant createdAt;
    private Long createdBy;
}

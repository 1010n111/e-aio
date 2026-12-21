package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.employee_sensitive")
public class EmployeeSensitive {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long employeeId;
    private String idCardCipher;
    private String idCardHash;
    private String bankAccountCipher;
    private String bankName;
    private String kid;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

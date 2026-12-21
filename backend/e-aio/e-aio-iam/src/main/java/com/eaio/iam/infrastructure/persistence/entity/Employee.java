package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;
import java.time.LocalDate;

@Data
@TableName("eaio_iam.employee")
public class Employee {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private String employeeNo;
    private String name;
    private String gender;
    private LocalDate birthDate;
    private LocalDate hireDate;
    private LocalDate leaveDate;
    private String employmentType;
    private String status;
    private String workEmail;
    private String workPhone;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}

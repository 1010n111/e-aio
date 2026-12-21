package com.eaio.iam.api.dto;

import java.time.LocalDate;

public record EmployeeSaveCmd(
        Long id,
        Long userId,
        String employeeNo,
        String name,
        String hireDate,
        LocalDate leaveDate,
        String employmentType,
        String status,
        String idCard,
        String bankAccount,
        String bankName) {
}

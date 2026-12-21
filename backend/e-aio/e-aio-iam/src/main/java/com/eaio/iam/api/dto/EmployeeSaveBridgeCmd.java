package com.eaio.iam.api.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.NotNull;

public record EmployeeSaveBridgeCmd(
        Long id,
        @NotNull Long userId,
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

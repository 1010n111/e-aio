package com.eaio.iam.api.dto;

import java.time.LocalDate;

public record EmployeeDTO(
        Long id,
        Long userId,
        String employeeNo,
        String name,
        String gender,
        LocalDate birthDate,
        LocalDate hireDate,
        LocalDate leaveDate,
        String employmentType,
        String status,
        String workEmail,
        String workPhone,
        String idCardMasked,
        String bankAccountMasked) {
}

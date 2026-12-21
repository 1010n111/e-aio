package com.eaio.iam.api;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.EmployeeDTO;
import com.eaio.iam.api.dto.EmployeeQuery;
import com.eaio.iam.api.dto.EmployeeSaveCmd;

import java.util.Optional;

public interface EmployeeApi {
    Optional<EmployeeDTO> getByUserId(long userId);
    PageResult<EmployeeDTO> getPage(EmployeeQuery query);
    void up(EmployeeSaveCmd cmd);
}

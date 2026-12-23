package com.eaio.mdm.api.dto;

import java.util.List;

import com.eaio.mdm.api.MaintainScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record MdTypeSaveCmd(Long id, @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{1,31}$") String code,
                            @NotBlank String name, String description, @NotNull MaintainScope maintainScope,
                            boolean approvalRequired, boolean dedupEnabled, List<String> dedupKeys,
                            boolean codeRuleEnabled) {
}

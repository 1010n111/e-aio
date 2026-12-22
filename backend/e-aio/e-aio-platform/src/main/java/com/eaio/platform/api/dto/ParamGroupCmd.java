package com.eaio.platform.api.dto;

import jakarta.validation.constraints.Size;

public record ParamGroupCmd(@Size(max = 64) String paramGroup) {
}

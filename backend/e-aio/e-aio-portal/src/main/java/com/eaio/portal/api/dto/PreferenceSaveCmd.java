package com.eaio.portal.api.dto;

import java.util.Map;

public record PreferenceSaveCmd(Map<String, Object> values) {
}

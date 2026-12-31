package com.eaio.portal.api.dto;

public record QuickEntrySaveCmd(Long id, String name, String icon, String route, String permission,
                                Integer sortOrder) {
}

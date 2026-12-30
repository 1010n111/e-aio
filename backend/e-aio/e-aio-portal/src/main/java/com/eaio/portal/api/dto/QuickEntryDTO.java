package com.eaio.portal.api.dto;

public record QuickEntryDTO(Long id, String name, String icon, String route, String permission,
                            int sortOrder) {
}

package com.eaio.oa.api.dto;


public record KbSaveCmd(Long id, String name,
                        String description, String visibility) {
}

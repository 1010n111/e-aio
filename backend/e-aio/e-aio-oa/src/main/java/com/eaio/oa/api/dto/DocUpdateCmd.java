package com.eaio.oa.api.dto;
import java.util.List;


public record DocUpdateCmd(Long id, String name, String summary,
                           String visibility, List<String> tags) {
}

package com.eaio.oa.api.dto;
import java.util.List;


public record KbArticleSaveCmd(Long id, Long kbId, Long categoryId,
                               String title, String content,
                               String contentFormat, List<String> tags) {
}

package com.eaio.oa.kb;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.eaio.oa.api.dto.KbArticleDTO;
import com.eaio.oa.api.dto.KbArticleQuery;
import com.eaio.oa.api.dto.KbArticleSaveCmd;
import com.eaio.oa.api.dto.KbSearchQuery;
import com.eaio.oa.api.dto.OaIdCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/kbArticle")
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbArticleController {

    private static final ObjectMapper LENIENT_MAPPER = new ObjectMapper();

    private final KbArticleService articleService;

    public KbArticleController(KbArticleService articleService) {
        this.articleService = articleService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:kbArticle:list')")
    public PageResult<KbArticleDTO> getPage(@RequestBody(required = false) KbArticleQuery query) {
        return articleService.page(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('oa:kbArticle:read')")
    public KbArticleDTO get(@RequestBody OaIdCmd cmd) {
        return articleService.get(cmd == null ? null : cmd.id());
    }

    @PostMapping("/Search")
    @PreAuthorize("hasAuthority('oa:kbArticle:list')")
    public PageResult<KbArticleDTO> search(@RequestBody(required = false) String body) {
        return articleService.searchArticles(parseSearchQuery(body));
    }

    private static KbSearchQuery parseSearchQuery(String body) {
        if (body == null || body.isBlank()) {
            return new KbSearchQuery(null, null, null, 0, 0);
        }
        try {
            JsonNode node = LENIENT_MAPPER.readTree(body);
            if (node == null || node.isNull()) {
                return new KbSearchQuery(null, null, null, 0, 0);
            }
            if (!node.isObject()) {
                throw new BusinessException(ErrorCode.PARAM_INVALID);
            }
            return new KbSearchQuery(longOrNull(node, "kbId"), longOrNull(node, "categoryId"),
                    textOrNull(node, "keyword"), intOrZero(node, "pageNum"), intOrZero(node, "pageSize"));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
    }

    private static Long longOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (value.isNumber()) {
            return value.asLong();
        }
        String text = value.asText(null);
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
    }

    private static int intOrZero(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isMissingNode()) {
            return 0;
        }
        if (value.isNumber()) {
            return value.asInt();
        }
        try {
            return Integer.parseInt(value.asText().trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        return value.asText();
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAnyAuthority('oa:kbArticle:create','oa:kbArticle:edit')")
    public KbArticleDTO save(@RequestBody KbArticleSaveCmd cmd) {
        return articleService.save(cmd);
    }

    @PostMapping("/Publish")
    @PreAuthorize("hasAuthority('oa:kbArticle:publish')")
    public KbArticleDTO publish(@RequestBody OaIdCmd cmd) {
        return articleService.publish(cmd == null ? null : cmd.id());
    }

    @PostMapping("/Archive")
    @PreAuthorize("hasAuthority('oa:kbArticle:archive')")
    public KbArticleDTO archive(@RequestBody OaIdCmd cmd) {
        return articleService.archive(cmd == null ? null : cmd.id());
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('oa:kbArticle:delete')")
    public void delete(@RequestBody OaIdCmd cmd) {
        articleService.delete(cmd == null ? null : cmd.id());
    }
}

package com.eaio.oa.kb;

import com.eaio.common.api.PageResult;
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
    public PageResult<KbArticleDTO> search(@RequestBody(required = false) KbSearchQuery query) {
        return articleService.searchArticles(query);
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

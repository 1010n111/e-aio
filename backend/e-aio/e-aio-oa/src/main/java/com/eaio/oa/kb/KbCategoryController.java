package com.eaio.oa.kb;

import java.util.List;

import com.eaio.oa.api.dto.KbCategoryDTO;
import com.eaio.oa.api.dto.KbCategorySaveCmd;
import com.eaio.oa.api.dto.KbCategoryTreeQuery;
import com.eaio.oa.api.dto.OaIdCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/kbCategory")
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbCategoryController {

    private final KbCategoryService categoryService;

    public KbCategoryController(KbCategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @PostMapping("/GetTree")
    @PreAuthorize("hasAuthority('oa:kb:list')")
    public List<KbCategoryDTO> getTree(@RequestBody(required = false) KbCategoryTreeQuery query) {
        return categoryService.tree(query);
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('oa:kb:edit')")
    public KbCategoryDTO save(@RequestBody KbCategorySaveCmd cmd) {
        return categoryService.save(cmd);
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('oa:kb:edit')")
    public void delete(@RequestBody OaIdCmd cmd) {
        categoryService.delete(cmd == null ? null : cmd.id());
    }
}

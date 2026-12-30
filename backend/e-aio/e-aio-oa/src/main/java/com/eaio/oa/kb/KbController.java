package com.eaio.oa.kb;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.KbChangeStatusCmd;
import com.eaio.oa.api.dto.KbDTO;
import com.eaio.oa.api.dto.KbDTOPageQuery;
import com.eaio.oa.api.dto.KbSaveCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/kb")
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbController {

    private final KbService kbService;

    public KbController(KbService kbService) {
        this.kbService = kbService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:kb:list')")
    public PageResult<KbDTO> getPage(@RequestBody(required = false) KbDTOPageQuery query) {
        return kbService.page(query);
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAnyAuthority('oa:kb:create','oa:kb:edit')")
    public KbDTO save(@RequestBody KbSaveCmd cmd) {
        return kbService.save(cmd);
    }

    @PostMapping("/ChangeStatus")
    @PreAuthorize("hasAuthority('oa:kb:edit')")
    public KbDTO changeStatus(@RequestBody KbChangeStatusCmd cmd) {
        return kbService.changeStatus(cmd);
    }
}

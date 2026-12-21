package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.OrgLifecycleApi;
import com.eaio.iam.api.dto.OrgDeregisterPreviewDTO;
import com.eaio.iam.api.dto.OrgLifecycleDTO;
import com.eaio.iam.api.dto.OrgMoveCmd;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.OrgQuery;
import com.eaio.iam.api.dto.OrgSaveCmd;
import com.eaio.iam.api.dto.OrgTreeDTO;
import com.eaio.iam.api.dto.OrgTreeQuery;
import com.eaio.iam.api.dto.SimpleIdCmd;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/org")
@ConditionalOnProperty(name = "spring.datasource.url")
public class OrgController {

    private final OrgApi orgApi;
    private final OrgLifecycleApi lifecycleApi;

    public OrgController(OrgApi orgApi, OrgLifecycleApi lifecycleApi) {
        this.orgApi = orgApi;
        this.lifecycleApi = lifecycleApi;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public OrgNodeDTO get(@Valid @RequestBody SimpleIdCmd cmd) {
        return orgApi.get(cmd.id()).orElse(null);
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public PageResult<OrgNodeDTO> getPage(@RequestBody(required = false) OrgQuery query) {
        return orgApi.getPage(query);
    }

    @PostMapping("/Tree")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public OrgTreeDTO tree(@RequestBody(required = false) OrgTreeQuery query) {
        OrgTreeQuery q = query == null ? new OrgTreeQuery(null, 3) : query;
        return orgApi.tree(q.rootId(), q.depth());
    }

    @PostMapping("/Children")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public List<OrgNodeDTO> children(@Valid @RequestBody SimpleIdCmd cmd) {
        return orgApi.children(cmd.id());
    }

    @PostMapping("/Descendants")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public List<OrgNodeDTO> descendants(@Valid @RequestBody SimpleIdCmd cmd) {
        return orgApi.descendants(cmd.id());
    }

    @PostMapping("/SubtreeIds")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public List<Long> subtreeIds(@Valid @RequestBody SimpleIdCmd cmd) {
        return orgApi.subtreeIds(cmd.id());
    }

    @PostMapping("/PathOf")
    @PreAuthorize("hasAuthority('iam:org:list')")
    public String pathOf(@Valid @RequestBody SimpleIdCmd cmd) {
        return orgApi.pathOf(cmd.id());
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:org:add')")
    public long add(@Valid @RequestBody OrgSaveCmd cmd) {
        return orgApi.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:org:up')")
    public void up(@Valid @RequestBody OrgSaveCmd cmd) {
        orgApi.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:org:del')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        orgApi.del(cmd.id());
    }

    @PostMapping("/Move")
    @PreAuthorize("hasAuthority('iam:org:move')")
    public void move(@Valid @RequestBody OrgMoveCmd cmd) {
        orgApi.move(cmd);
    }

    @PostMapping("/Transition")
    @PreAuthorize("hasAuthority('iam:org:lifecycle')")
    public OrgLifecycleDTO transition(@Valid @RequestBody TransitionBody body) {
        return lifecycleApi.transition(body.nodeId(), body.targetState(), body.reason());
    }

    @PostMapping("/DeregisterPreview")
    @PreAuthorize("hasAuthority('iam:org:lifecycle')")
    public OrgDeregisterPreviewDTO deregisterPreview(@Valid @RequestBody SimpleIdCmd cmd) {
        return lifecycleApi.deregisterPreview(cmd.id());
    }

    public record TransitionBody(Long nodeId, String targetState, String reason) {
    }
}

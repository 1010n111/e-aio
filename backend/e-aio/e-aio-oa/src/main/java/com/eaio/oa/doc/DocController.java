package com.eaio.oa.doc;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.common.api.Result;
import com.eaio.oa.api.dto.DocDTO;
import com.eaio.oa.api.dto.DocGrantCmd;
import com.eaio.oa.api.dto.DocPermissionDTO;
import com.eaio.oa.api.dto.DocQuery;
import com.eaio.oa.api.dto.DocRestoreCmd;
import com.eaio.oa.api.dto.DocRevokeCmd;
import com.eaio.oa.api.dto.DocUpdateCmd;
import com.eaio.oa.api.dto.DocVersionDTO;
import com.eaio.oa.api.dto.OaIdCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/oa/doc")
@ConditionalOnProperty(name = "spring.datasource.url")
public class DocController {

    private final DocService docService;

    public DocController(DocService docService) {
        this.docService = docService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:doc:list')")
    public PageResult<DocDTO> getPage(@RequestBody(required = false) DocQuery query) {
        return docService.page(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('oa:doc:read')")
    public DocDTO get(@RequestBody OaIdCmd cmd) {
        return docService.get(cmd);
    }

    @PostMapping(value = "/Create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('oa:doc:create')")
    public DocDTO create(@RequestParam("name") String name,
            @RequestParam(value = "summary", required = false) String summary,
            @RequestParam(value = "visibility", required = false) String visibility,
            @RequestParam(value = "tags", required = false) String tags,
            @RequestParam("file") MultipartFile file) {
        return docService.create(file, name, summary, visibility, tags);
    }

    @PostMapping("/Update")
    @PreAuthorize("hasAuthority('oa:doc:edit')")
    public DocDTO update(@RequestBody DocUpdateCmd cmd) {
        return docService.update(cmd);
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('oa:doc:delete')")
    public void delete(@RequestBody OaIdCmd cmd) {
        docService.delete(cmd);
    }

    @PostMapping(value = "/UploadVersion", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('oa:doc:upload')")
    public DocDTO uploadVersion(@RequestParam("id") Long id,
            @RequestParam(value = "comment", required = false) String comment,
            @RequestParam("file") MultipartFile file) {
        return docService.uploadVersion(id, comment, file);
    }

    @PostMapping("/GetVersions")
    @PreAuthorize("hasAuthority('oa:doc:read')")
    public List<DocVersionDTO> getVersions(@RequestBody OaIdCmd cmd) {
        return docService.getVersions(cmd);
    }

    @PostMapping("/RestoreVersion")
    @PreAuthorize("hasAuthority('oa:doc:edit')")
    public DocDTO restoreVersion(@RequestBody DocRestoreCmd cmd) {
        return docService.restoreVersion(cmd);
    }

    @PostMapping("/Grant")
    @PreAuthorize("hasAuthority('oa:doc:permission')")
    public void grant(@RequestBody DocGrantCmd cmd) {
        docService.grant(cmd);
    }

    @PostMapping("/Revoke")
    @PreAuthorize("hasAuthority('oa:doc:permission')")
    public void revoke(@RequestBody DocRevokeCmd cmd) {
        docService.revoke(cmd);
    }

    @PostMapping("/GetPermissions")
    @PreAuthorize("hasAuthority('oa:doc:permission')")
    public List<DocPermissionDTO> getPermissions(@RequestBody OaIdCmd cmd) {
        return docService.getPermissions(cmd);
    }

    @PostMapping("/Download")
    @PreAuthorize("hasAuthority('oa:doc:download')")
    public Result<String> download(@RequestBody OaIdCmd cmd) {
        return Result.ok(docService.download(cmd));
    }
}

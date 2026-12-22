package com.eaio.platform.infrastructure.web;

import java.io.IOException;
import java.io.InputStream;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.FileBindCmd;
import com.eaio.platform.api.dto.FileChunkCmd;
import com.eaio.platform.api.dto.FileChunkResult;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileDelCmd;
import com.eaio.platform.api.dto.FileDownloadCmd;
import com.eaio.platform.api.dto.FileIdCmd;
import com.eaio.platform.api.dto.FileMergeCmd;
import com.eaio.platform.api.dto.FileQuery;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.application.FileAppService;
import com.eaio.platform.application.file.FileDownloadResource;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class FileController {

    private final FileAppService service;

    public FileController(FileAppService service) {
        this.service = service;
    }


    @PostMapping("/platform/file/Upload")
    @PreAuthorize("hasAuthority('platform:file:upload')")
    public FileDTO upload(@RequestParam("file") MultipartFile file,
            @RequestParam(value = "bizType", required = false) String bizType,
            @RequestParam(value = "bizId", required = false) Long bizId) throws IOException {
        try (InputStream in = file.getInputStream()) {
            FileUploadCmd cmd = new FileUploadCmd(file.getOriginalFilename(), file.getContentType(),
                    file.getSize(), in, bizType, bizId);
            return service.upload(cmd);
        }
    }

    @PostMapping("/platform/file/UploadChunk")
    @PreAuthorize("hasAuthority('platform:file:upload')")
    public FileChunkResult uploadChunk(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "chunk", required = false) MultipartFile chunk,
            @RequestParam("uploadId") String uploadId,
            @RequestParam("chunkIndex") int chunkIndex,
            @RequestParam(value = "chunkTotal", required = false) Integer chunkTotal,
            @RequestParam(value = "chunkSize", required = false) Integer chunkSize,
            @RequestParam("chunkSha256") String chunkSha256,
            @RequestParam(value = "fileName", required = false) String fileName,
            @RequestParam(value = "expectedSize", required = false) Long expectedSize,
            @RequestParam(value = "fileSha256", required = false) String fileSha256) throws IOException {
        MultipartFile part = file != null ? file : chunk;
        if (part == null) {
            throw new IllegalArgumentException("缺少分片文件");
        }
        try (InputStream in = part.getInputStream()) {
            return service.uploadChunk(new FileChunkCmd(uploadId, chunkIndex, chunkTotal, chunkSize,
                    chunkSha256, fileName, expectedSize, fileSha256, in));
        }
    }

    @PostMapping("/platform/file/MergeChunks")
    @PreAuthorize("hasAuthority('platform:file:upload')")
    public FileDTO mergeChunks(@Valid @RequestBody FileMergeCmd cmd) {
        return service.mergeChunks(cmd);
    }


    @PostMapping("/platform/file/GetMeta")
    @PreAuthorize("hasAuthority('platform:file:get')")
    public FileDTO getMeta(@Valid @RequestBody FileIdCmd cmd) {
        service.requireVisible(cmd.fileId());
        return service.getMeta(cmd.fileId());
    }

    @PostMapping("/platform/file/GetUrl")
    @PreAuthorize("hasAuthority('platform:file:get')")
    public FileUrlDTO getUrl(@Valid @RequestBody FileUrlCmd cmd) {
        service.requireVisible(cmd.fileId());
        return service.getUrl(cmd.fileId(), cmd.expireSeconds() == null ? 0 : cmd.expireSeconds());
    }

    @PostMapping("/platform/file/GetPage")
    @PreAuthorize("hasAuthority('platform:file:list')")
    public PageResult<FileDTO> getPage(@RequestBody(required = false) FileQuery query) {
        return service.page(query);
    }


    @PostMapping("/platform/file/Download")
    @PreAuthorize("hasAuthority('platform:file:download')")
    public ResponseEntity<Resource> download(@Valid @RequestBody FileIdCmd cmd) {
        return openDownload(cmd.fileId());
    }

    @GetMapping("/platform/file/Download")
    public ResponseEntity<Resource> downloadBySignature(@RequestParam("fileId") long fileId,
            @RequestParam(value = "exp", required = false) String exp,
            @RequestParam(value = "sig", required = false) String sig) {
        service.requireValidPresign(fileId, exp, sig);
        return openDownload(fileId);
    }


    @PostMapping("/platform/file/Bind")
    @PreAuthorize("hasAuthority('platform:file:bind')")
    public void bind(@Valid @RequestBody FileBindCmd cmd) {
        service.bind(cmd);
    }

    @PostMapping("/platform/file/Del")
    @PreAuthorize("hasAuthority('platform:file:del')")
    public void del(@Valid @RequestBody FileDelCmd cmd) {
        service.requireVisible(cmd.fileId());
        service.del(cmd);
    }


    private ResponseEntity<Resource> openDownload(long fileId) {
        service.requireVisible(fileId);
        FileDownloadCmd cmd = FileDownloadCmd.attachment(fileId, null);
        service.auditDownload(cmd);
        Resource resource = service.download(cmd);
        String contentType = resource instanceof FileDownloadResource
                ? service.getMeta(fileId).contentType()
                : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        HttpHeaders headers = FileDownloadHeaders.of(contentType, resource.getFilename());
        return ResponseEntity.ok().headers(headers).body(resource);
    }
}

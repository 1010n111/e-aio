package com.eaio.platform.application;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileBindCmd;
import com.eaio.platform.api.dto.FileChunkCmd;
import com.eaio.platform.api.dto.FileChunkResult;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileDownloadCmd;
import com.eaio.platform.api.dto.FileQuery;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.api.dto.FileMergeCmd;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class FileApiImpl implements FileApi {

    private final FileAppService service;

    public FileApiImpl(FileAppService service) {
        this.service = service;
    }

    @Override
    public FileDTO upload(FileUploadCmd cmd) {
        return service.upload(cmd);
    }

    FileDTO upload(FileUploadCmd cmd, String source) {
        return service.upload(cmd, source);
    }

    @Override
    public FileChunkResult uploadChunk(FileChunkCmd cmd) {
        return service.uploadChunk(cmd);
    }

    @Override
    public FileDTO mergeChunks(FileMergeCmd cmd) {
        return service.mergeChunks(cmd);
    }

    @Override
    public Resource download(FileDownloadCmd cmd) {
        return service.download(cmd);
    }

    @Override
    public FileUrlDTO getUrl(long fileId, int expireSeconds) {
        return service.getUrl(fileId, expireSeconds);
    }

    @Override
    public FileDTO getMeta(long fileId) {
        return service.getMeta(fileId);
    }

    @Override
    public void del(long fileId) {
        service.del(fileId);
    }

    @Override
    public void bind(String bizType, long bizId, List<Long> fileIds) {
        service.bind(new FileBindCmd(bizType, bizId, fileIds));
    }

    @Override
    public PageResult<FileDTO> getPage(FileQuery query) {
        return service.page(query);
    }
}

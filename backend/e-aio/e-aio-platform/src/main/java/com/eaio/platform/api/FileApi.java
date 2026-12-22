package com.eaio.platform.api;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.FileBindCmd;
import com.eaio.platform.api.dto.FileChunkCmd;
import com.eaio.platform.api.dto.FileChunkResult;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileDownloadCmd;
import com.eaio.platform.api.dto.FileQuery;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.eaio.platform.api.dto.FileMergeCmd;
import org.springframework.core.io.Resource;

public interface FileApi {


    FileDTO upload(FileUploadCmd cmd);

    FileChunkResult uploadChunk(FileChunkCmd cmd);

    FileDTO mergeChunks(FileMergeCmd cmd);

    Resource download(FileDownloadCmd cmd);

    FileUrlDTO getUrl(long fileId, int expireSeconds);

    FileDTO getMeta(long fileId);

    void del(long fileId);

    void bind(String bizType, long bizId, List<Long> fileIds);

    PageResult<FileDTO> getPage(FileQuery query);

    default void bind(FileBindCmd cmd) {
        bind(cmd.bizType(), cmd.bizId(), cmd.fileIds());
    }
}

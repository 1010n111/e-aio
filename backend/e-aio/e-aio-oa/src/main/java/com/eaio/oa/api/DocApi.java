package com.eaio.oa.api;

import java.util.List;
import java.util.Optional;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.DocDTO;
import com.eaio.oa.api.dto.DocQuery;

public interface DocApi {

    Optional<DocDTO> getDoc(long docId);

    PageResult<DocDTO> getDocs(DocQuery query);

    boolean canRead(long docId, long userId);

    List<Long> getFileIds(long docId);
}

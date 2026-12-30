package com.eaio.oa.api;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.KbArticleDTO;
import com.eaio.oa.api.dto.KbSearchQuery;

public interface KbApi {

    PageResult<KbArticleDTO> searchArticles(KbSearchQuery query);
}

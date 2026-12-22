package com.eaio.platform.api;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeDTO;
import com.eaio.platform.api.dto.DictTypeQuery;
import com.eaio.platform.api.dto.DictTypeSaveCmd;

public interface DictApi {

    List<DictItemDTO> getItems(String typeCode);

    String getLabel(String typeCode, String value);

    PageResult<DictTypeDTO> getPage(DictTypeQuery query);

    DictTypeDTO add(DictTypeSaveCmd cmd);

    DictTypeDTO up(DictTypeSaveCmd cmd);

    void del(long id);

    void refresh(String typeCode);


    DictItemDTO addItem(DictItemSaveCmd cmd);

    DictItemDTO upItem(DictItemSaveCmd cmd);

    void delItem(long id);
}

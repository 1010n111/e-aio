package com.eaio.platform.application;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.DictApi;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeDTO;
import com.eaio.platform.api.dto.DictTypeQuery;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import org.springframework.stereotype.Component;

@Component
public class DictApiImpl implements DictApi {

    private final DictAppService service;

    public DictApiImpl(DictAppService service) {
        this.service = service;
    }

    @Override
    public List<DictItemDTO> getItems(String typeCode) {
        return service.getItems(typeCode);
    }

    @Override
    public String getLabel(String typeCode, String value) {
        return service.getLabel(typeCode, value);
    }

    @Override
    public PageResult<DictTypeDTO> getPage(DictTypeQuery query) {
        return service.pageTypes(query);
    }

    @Override
    public DictTypeDTO add(DictTypeSaveCmd cmd) {
        return service.addType(cmd);
    }

    @Override
    public DictTypeDTO up(DictTypeSaveCmd cmd) {
        return service.upType(cmd);
    }

    @Override
    public void del(long id) {
        service.delType(id);
    }

    @Override
    public void refresh(String typeCode) {
        service.refresh(typeCode);
    }

    @Override
    public DictItemDTO addItem(DictItemSaveCmd cmd) {
        return service.addItem(cmd);
    }

    @Override
    public DictItemDTO upItem(DictItemSaveCmd cmd) {
        return service.upItem(cmd);
    }

    @Override
    public void delItem(long id) {
        service.delItem(id);
    }
}

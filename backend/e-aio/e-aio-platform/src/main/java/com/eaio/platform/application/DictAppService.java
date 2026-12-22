package com.eaio.platform.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemQuery;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeDTO;
import com.eaio.platform.api.dto.DictTypeQuery;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import com.eaio.platform.application.dict.DictDtoMapper;
import com.eaio.platform.application.dict.DictResolver;
import com.eaio.platform.application.event.PlatformEventPublisher;
import com.eaio.platform.application.param.ParamContextProvider;
import com.eaio.platform.domain.dict.DictItem;
import com.eaio.platform.domain.dict.DictStatus;
import com.eaio.platform.domain.dict.DictType;
import com.eaio.platform.events.DictChangedEvent;
import com.eaio.platform.infrastructure.persistence.DictStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DictAppService {

    private static final Logger log = LoggerFactory.getLogger(DictAppService.class);

    private static final String ACTION_ADD = "ADD";
    private static final String ACTION_UP = "UP";
    private static final String ACTION_DEL = "DEL";

    private final DictStore store;
    private final DictResolver resolver;
    private final DictDtoMapper dtoMapper;
    private final ParamContextProvider contexts;
    private final PlatformEventPublisher publisher;
    private final IdGenerator idGenerator;

    public DictAppService(DictStore store, DictResolver resolver, DictDtoMapper dtoMapper,
            ParamContextProvider contexts, PlatformEventPublisher publisher, IdGenerator idGenerator) {
        this.store = store;
        this.resolver = resolver;
        this.dtoMapper = dtoMapper;
        this.contexts = contexts;
        this.publisher = publisher;
        this.idGenerator = idGenerator;
    }


    public PageResult<DictTypeDTO> pageTypes(DictTypeQuery query) {
        IPage<DictType> page = store.page(query);
        List<DictType> rows = page.getRecords();
        Map<String, Integer> counts = store.countItemsByTypeCodes(
                rows.stream().map(DictType::getTypeCode).toList());
        List<DictTypeDTO> records = new ArrayList<>(rows.size());
        for (DictType row : rows) {
            records.add(dtoMapper.toDto(row, counts.getOrDefault(row.getTypeCode(), 0)));
        }
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    public DictTypeDTO typeById(long id) {
        DictType row = store.rowById(id);
        if (row == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：id=" + id);
        }
        return dtoMapper.toDto(row, (int) store.countItems(row.getTypeCode()));
    }

    public PageResult<DictItemDTO> pageItems(DictItemQuery query) {
        IPage<DictItem> page = store.pageItems(query);
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(),
                page.getRecords().stream().map(dtoMapper::toDto).toList());
    }

    public List<DictItemDTO> getItems(String typeCode) {
        return resolver.enabledItems(typeCode).stream().map(dtoMapper::toDto).toList();
    }

    public String getLabel(String typeCode, String value) {
        return resolver.getLabel(typeCode, value);
    }


    @Transactional
    public DictTypeDTO addType(DictTypeSaveCmd cmd) {
        String typeCode = cmd.typeCode().trim();
        DictStatus status = statusOf(cmd.status());
        if (store.rowByTypeCode(typeCode) != null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND,
                    "字典类型编码已存在：" + typeCode + "（段内没有 dict 专用的重复码，按 5.2 用 20003）");
        }
        long operator = contexts.current().userId();
        DictType type = new DictType();
        type.setId(idGenerator.nextId());
        type.setTypeCode(typeCode);
        type.setTypeName(cmd.typeName().trim());
        type.setStatus(status.name());
        type.setBuiltin(false);
        type.setRemark(cmd.remark());
        type.setCreatedAt(Instant.now());
        type.setCreatedBy(operator);
        type.setVersion(0);
        type.setDeleted(false);
        store.insert(type);
        publishChanged(ACTION_ADD, typeCode, null, operator);
        return dtoMapper.toDto(type, 0);
    }

    @Transactional
    public DictTypeDTO upType(DictTypeSaveCmd cmd) {
        String typeCode = cmd.typeCode().trim();
        if (cmd.version() == null) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT, "更新字典类型必须带 version（乐观锁，P1 册 5.3）");
        }
        DictType existing = store.rowByTypeCode(typeCode);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：" + typeCode);
        }
        DictStatus status = statusOf(cmd.status(), existing.getStatus());
        long operator = contexts.current().userId();
        existing.setTypeName(cmd.typeName().trim());
        existing.setStatus(status.name());
        existing.setRemark(cmd.remark());
        existing.setUpdatedAt(Instant.now());
        existing.setUpdatedBy(operator);
        existing.setVersion(cmd.version());
        if (store.updateById(existing) == 0) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT, "字典类型已被他人修改（version 过期）：" + typeCode);
        }
        publishChanged(ACTION_UP, typeCode, null, operator);
        return dtoMapper.toDto(existing, (int) store.countItems(typeCode));
    }

    @Transactional
    public void delType(long id, int version) {
        DictType existing = store.rowById(id);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：id=" + id);
        }
        if (store.countItems(existing.getTypeCode()) > 0) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_IN_USE,
                    "字典类型下仍有字典项，不能删除：" + existing.getTypeCode());
        }
        requireNotBuiltin(existing);
        requireVersion(existing.getVersion(), version, "字典类型", existing.getTypeCode());
        long operator = contexts.current().userId();
        store.deleteById(existing);
        publishChanged(ACTION_DEL, existing.getTypeCode(), null, operator);
    }

    public void delType(long id) {
        DictType existing = store.rowById(id);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：id=" + id);
        }
        delType(id, existing.getVersion() == null ? 0 : existing.getVersion());
    }

    public void refresh(String typeCode) {
        if (store.rowByTypeCode(typeCode) == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：" + typeCode);
        }
        resolver.invalidate(typeCode);
    }

    @Transactional
    public DictItemDTO addItem(DictItemSaveCmd cmd) {
        String typeCode = cmd.typeCode().trim();
        String itemValue = cmd.itemValue().trim();
        if (store.rowByTypeCode(typeCode) == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在：" + typeCode);
        }
        if (store.rowByTypeValue(typeCode, itemValue) != null) {
            throw new BusinessException(PlatformErrorCode.DICT_ITEM_DUPLICATED,
                    "字典项值重复：" + typeCode + " / " + itemValue);
        }
        long operator = contexts.current().userId();
        DictItem item = new DictItem();
        item.setId(idGenerator.nextId());
        item.setTypeCode(typeCode);
        item.setItemValue(itemValue);
        item.setItemLabel(cmd.itemLabel().trim());
        item.setSortNo(cmd.sortNo() == null ? 0 : cmd.sortNo());
        item.setStatus(statusOf(cmd.status()).name());
        item.setIsDefault(cmd.isDefault() != null && cmd.isDefault());
        item.setExtJson(cmd.extJson());
        item.setCreatedAt(Instant.now());
        item.setCreatedBy(operator);
        item.setVersion(0);
        item.setDeleted(false);
        store.insertItem(item);
        publishChanged(ACTION_ADD, typeCode, itemValue, operator);
        return dtoMapper.toDto(item);
    }

    @Transactional
    public DictItemDTO upItem(DictItemSaveCmd cmd) {
        String typeCode = cmd.typeCode().trim();
        String itemValue = cmd.itemValue().trim();
        if (cmd.version() == null) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT, "更新字典项必须带 version（乐观锁，P1 册 5.3）");
        }
        DictItem existing = store.rowByTypeValue(typeCode, itemValue);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND,
                    "字典项不存在：" + typeCode + " / " + itemValue);
        }
        DictStatus status = statusOf(cmd.status(), existing.getStatus());
        long operator = contexts.current().userId();
        existing.setItemLabel(cmd.itemLabel().trim());
        existing.setSortNo(cmd.sortNo() == null ? existing.getSortNo() : cmd.sortNo());
        existing.setStatus(status.name());
        existing.setIsDefault(cmd.isDefault() != null && cmd.isDefault());
        existing.setExtJson(cmd.extJson());
        existing.setUpdatedAt(Instant.now());
        existing.setUpdatedBy(operator);
        existing.setVersion(cmd.version());
        if (store.updateItemById(existing) == 0) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT,
                    "字典项已被他人修改（version 过期）：" + typeCode + " / " + itemValue);
        }
        publishChanged(ACTION_UP, typeCode, itemValue, operator);
        return dtoMapper.toDto(existing);
    }

    @Transactional
    public void delItem(long id, int version) {
        DictItem existing = store.rowItemById(id);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典项不存在：id=" + id);
        }
        DictType type = store.rowByTypeCode(existing.getTypeCode());
        if (type != null) {
            requireNotBuiltin(type);
        }
        requireVersion(existing.getVersion(), version, "字典项", existing.getTypeCode() + " / " + existing.getItemValue());
        long operator = contexts.current().userId();
        store.deleteItemById(existing);
        publishChanged(ACTION_DEL, existing.getTypeCode(), existing.getItemValue(), operator);
    }

    public void delItem(long id) {
        DictItem existing = store.rowItemById(id);
        if (existing == null) {
            throw new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典项不存在：id=" + id);
        }
        delItem(id, existing.getVersion() == null ? 0 : existing.getVersion());
    }


    private static void requireNotBuiltin(DictType type) {
        if (type.isBuiltin()) {
            throw new BusinessException(PlatformErrorCode.PARAM_BUILTIN_READONLY,
                    "平台内置字典类型及其字典项不可删除：" + type.getTypeCode() + "（改值/停用仍允许）");
        }
    }

    private static void requireVersion(Integer current, int requested, String what, String identity) {
        if (current == null || current != requested) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT,
                    what + "已被他人修改（version 过期）：" + identity);
        }
    }

    private static DictStatus statusOf(String status) {
        if (status == null || status.isBlank()) {
            return DictStatus.ENABLED;
        }
        if (!DictStatus.isValid(status)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "字典状态非法（只能是 ENABLED/DISABLED）：" + status);
        }
        return DictStatus.fromName(status);
    }

    private static DictStatus statusOf(String status, String current) {
        return status == null || status.isBlank() ? DictStatus.fromName(current) : statusOf(status);
    }

    private void publishChanged(String action, String typeCode, String itemValue, long operator) {
        publisher.publish(new DictChangedEvent(idGenerator.nextStr(), Instant.now(), typeCode, itemValue,
                action, operator));
        log.info("字典变更：action={} typeCode={} itemValue={}", action, typeCode, itemValue);
    }
}

package com.eaio.platform.infrastructure.persistence;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.DictItemQuery;
import com.eaio.platform.api.dto.DictTypeQuery;
import com.eaio.platform.domain.dict.DictItem;
import com.eaio.platform.domain.dict.DictType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class DictStore {

    private static final Logger log = LoggerFactory.getLogger(DictStore.class);

    private static final Map<String, SFunction<DictType, ?>> TYPE_ORDER_COLUMNS = Map.of(
            "typeCode", DictType::getTypeCode,
            "typeName", DictType::getTypeName,
            "status", DictType::getStatus,
            "updatedAt", DictType::getUpdatedAt,
            "id", DictType::getId);

    private static final Map<String, SFunction<DictItem, ?>> ITEM_ORDER_COLUMNS = Map.of(
            "itemValue", DictItem::getItemValue,
            "itemLabel", DictItem::getItemLabel,
            "sortNo", DictItem::getSortNo,
            "status", DictItem::getStatus,
            "updatedAt", DictItem::getUpdatedAt,
            "id", DictItem::getId);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final ObjectProvider<DictTypeMapper> typeMappers;
    private final ObjectProvider<DictItemMapper> itemMappers;

    public DictStore(ObjectProvider<DictTypeMapper> typeMappers, ObjectProvider<DictItemMapper> itemMappers) {
        this.typeMappers = typeMappers;
        this.itemMappers = itemMappers;
    }


    public DictType rowByTypeCode(String typeCode) {
        return types().selectOne(new LambdaQueryWrapper<DictType>().eq(DictType::getTypeCode, typeCode));
    }

    public DictType rowById(long id) {
        return types().selectById(id);
    }

    public List<DictType> allTypes() {
        return types().selectList(new LambdaQueryWrapper<>());
    }

    public IPage<DictType> page(DictTypeQuery query) {
        DictTypeQuery actual = query == null ? new DictTypeQuery(null, null, null, null, null, null, null) : query;
        LambdaQueryWrapper<DictType> wrapper = new LambdaQueryWrapper<>();
        if (actual.typeCode() != null && !actual.typeCode().isBlank()) {
            wrapper.like(DictType::getTypeCode, actual.typeCode().trim());
        }
        if (actual.typeName() != null && !actual.typeName().isBlank()) {
            wrapper.like(DictType::getTypeName, actual.typeName().trim());
        }
        if (actual.status() != null && !actual.status().isBlank()) {
            wrapper.eq(DictType::getStatus, actual.status().trim().toUpperCase(Locale.ROOT));
        }
        if (!applyOrder(wrapper, TYPE_ORDER_COLUMNS, actual.orderBy(), actual.orderDir())) {
            wrapper.orderByAsc(DictType::getTypeCode);
        }
        return types().selectPage(new Page<>(pageNum(actual.pageNum()), pageSize(actual.pageSize())), wrapper);
    }

    public int insert(DictType type) {
        return types().insert(type);
    }

    public int updateById(DictType type) {
        return types().updateById(type);
    }

    public int deleteById(DictType type) {
        return types().deleteById(type);
    }


    public List<DictItem> itemsByTypeCode(String typeCode) {
        return items().selectList(new LambdaQueryWrapper<DictItem>()
                .eq(DictItem::getTypeCode, typeCode)
                .orderByAsc(DictItem::getSortNo)
                .orderByAsc(DictItem::getId));
    }

    public long countItems(String typeCode) {
        return items().selectCount(new LambdaQueryWrapper<DictItem>().eq(DictItem::getTypeCode, typeCode));
    }

    public Map<String, Integer> countItemsByTypeCodes(Collection<String> typeCodes) {
        if (typeCodes == null || typeCodes.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = items().selectMaps(new QueryWrapper<DictItem>()
                .select("type_code", "count(*) as item_count")
                .in("type_code", typeCodes)
                .groupBy("type_code"));
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Object code = row.get("type_code");
            Object count = row.get("item_count");
            if (code != null && count instanceof Number number) {
                counts.put(String.valueOf(code), number.intValue());
            }
        }
        return counts;
    }

    public DictItem rowByTypeValue(String typeCode, String itemValue) {
        return items().selectOne(new LambdaQueryWrapper<DictItem>()
                .eq(DictItem::getTypeCode, typeCode)
                .eq(DictItem::getItemValue, itemValue));
    }

    public DictItem rowItemById(long id) {
        return items().selectById(id);
    }

    public IPage<DictItem> pageItems(DictItemQuery query) {
        DictItemQuery actual = query == null ? new DictItemQuery(null, null, null, null, null, null, null) : query;
        LambdaQueryWrapper<DictItem> wrapper = new LambdaQueryWrapper<>();
        if (actual.typeCode() != null && !actual.typeCode().isBlank()) {
            wrapper.eq(DictItem::getTypeCode, actual.typeCode().trim());
        }
        if (actual.itemValue() != null && !actual.itemValue().isBlank()) {
            wrapper.like(DictItem::getItemValue, actual.itemValue().trim());
        }
        if (actual.status() != null && !actual.status().isBlank()) {
            wrapper.eq(DictItem::getStatus, actual.status().trim().toUpperCase(Locale.ROOT));
        }
        if (!applyOrder(wrapper, ITEM_ORDER_COLUMNS, actual.orderBy(), actual.orderDir())) {
            wrapper.orderByAsc(DictItem::getTypeCode).orderByAsc(DictItem::getSortNo);
        }
        return items().selectPage(new Page<>(pageNum(actual.pageNum()), pageSize(actual.pageSize())), wrapper);
    }

    public int insertItem(DictItem item) {
        return items().insert(item);
    }

    public int updateItemById(DictItem item) {
        return items().updateById(item);
    }

    public int deleteItemById(DictItem item) {
        return items().deleteById(item);
    }


    private static <T> boolean applyOrder(LambdaQueryWrapper<T> wrapper, Map<String, SFunction<T, ?>> columns,
            String orderBy, String orderDir) {
        SFunction<T, ?> column = columns.get(orderBy == null ? "" : orderBy.trim());
        if (column == null) {
            if (orderBy != null && !orderBy.isBlank()) {
                log.warn("忽略非白名单排序列 orderBy={}（登记白名单：{}）", orderBy, columns.keySet());
            }
            return false;
        }
        boolean asc = !"desc".equalsIgnoreCase(orderDir == null ? "" : orderDir.trim());
        wrapper.orderBy(true, asc, column);
        return true;
    }

    private static long pageNum(Integer requested) {
        return requested == null || requested < 1 ? 1L : requested;
    }

    private static long pageSize(Integer requested) {
        if (requested == null) {
            return DEFAULT_PAGE_SIZE;
        }
        return requested < 1 || requested > MAX_PAGE_SIZE ? DEFAULT_PAGE_SIZE : requested;
    }

    private DictTypeMapper types() {
        DictTypeMapper mapper = typeMappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("数据字典不可用：未配置数据库（无 DataSource/DictTypeMapper）。"
                    + "字典读写必须连库，不能静默返回空列表");
        }
        return mapper;
    }

    private DictItemMapper items() {
        DictItemMapper mapper = itemMappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("数据字典不可用：未配置数据库（无 DataSource/DictItemMapper）。"
                    + "字典读写必须连库，不能静默返回空列表");
        }
        return mapper;
    }
}

package com.eaio.platform.infrastructure.persistence;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.ParamQuery;
import com.eaio.platform.domain.param.ParamChangeLogItem;
import com.eaio.platform.domain.param.ParamItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class ParamStore {

    private static final Logger log = LoggerFactory.getLogger(ParamStore.class);

    private static final Map<String, SFunction<ParamItem, ?>> ORDER_COLUMNS = Map.of(
            "paramKey", ParamItem::getParamKey,
            "paramLevel", ParamItem::getParamLevel,
            "ownerId", ParamItem::getOwnerId,
            "paramGroup", ParamItem::getParamGroup,
            "updatedAt", ParamItem::getUpdatedAt,
            "id", ParamItem::getId);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final ObjectProvider<ParamMapper> paramMappers;
    private final ObjectProvider<ParamChangeLogMapper> logMappers;

    public ParamStore(ObjectProvider<ParamMapper> paramMappers, ObjectProvider<ParamChangeLogMapper> logMappers) {
        this.paramMappers = paramMappers;
        this.logMappers = logMappers;
    }

    public List<ParamItem> rowsByKey(String paramKey) {
        return params().selectList(new LambdaQueryWrapper<ParamItem>().eq(ParamItem::getParamKey, paramKey));
    }

    public List<ParamItem> rowsByGroup(String paramGroup) {
        return params().selectList(new LambdaQueryWrapper<ParamItem>().eq(ParamItem::getParamGroup, paramGroup));
    }

    public List<ParamItem> allRows() {
        return params().selectList(new LambdaQueryWrapper<>());
    }

    public ParamItem rowById(long id) {
        return params().selectById(id);
    }

    public ParamItem rowByKeyLevelOwner(String paramKey, String paramLevel, long ownerId) {
        return params().selectOne(new LambdaQueryWrapper<ParamItem>()
                .eq(ParamItem::getParamKey, paramKey)
                .eq(ParamItem::getParamLevel, paramLevel)
                .eq(ParamItem::getOwnerId, ownerId));
    }

    public IPage<ParamItem> page(ParamQuery query) {
        ParamQuery actual = query == null
                ? new ParamQuery(null, null, null, null, null, null, null, null)
                : query;
        long pageNum = actual.pageNum() == null || actual.pageNum() < 1 ? 1L : actual.pageNum();
        long pageSize = actual.pageSize() == null ? DEFAULT_PAGE_SIZE : actual.pageSize();
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            pageSize = DEFAULT_PAGE_SIZE;
        }
        LambdaQueryWrapper<ParamItem> wrapper = new LambdaQueryWrapper<>();
        if (actual.paramKey() != null && !actual.paramKey().isBlank()) {
            wrapper.like(ParamItem::getParamKey, actual.paramKey().trim());
        }
        if (actual.paramLevel() != null && !actual.paramLevel().isBlank()) {
            wrapper.eq(ParamItem::getParamLevel, actual.paramLevel().trim().toUpperCase(Locale.ROOT));
        }
        if (actual.ownerId() != null) {
            wrapper.eq(ParamItem::getOwnerId, actual.ownerId());
        }
        if (actual.paramGroup() != null && !actual.paramGroup().isBlank()) {
            wrapper.eq(ParamItem::getParamGroup, actual.paramGroup().trim());
        }
        applyOrder(wrapper, actual);
        return params().selectPage(new Page<>(pageNum, pageSize), wrapper);
    }

    private void applyOrder(LambdaQueryWrapper<ParamItem> wrapper, ParamQuery query) {
        SFunction<ParamItem, ?> column = ORDER_COLUMNS.get(query.orderBy() == null ? "" : query.orderBy().trim());
        if (column == null) {
            if (query.orderBy() != null && !query.orderBy().isBlank()) {
                log.warn("忽略非白名单排序列 orderBy={}（登记白名单：{}）", query.orderBy(), ORDER_COLUMNS.keySet());
            }
            wrapper.orderByAsc(ParamItem::getParamKey).orderByAsc(ParamItem::getParamLevel);
            return;
        }
        boolean asc = !"desc".equalsIgnoreCase(query.orderDir() == null ? "" : query.orderDir().trim());
        wrapper.orderBy(true, asc, column);
    }

    public int insert(ParamItem item) {
        return params().insert(item);
    }

    public int updateById(ParamItem item) {
        return params().updateById(item);
    }

    public int deleteById(ParamItem item) {
        return params().deleteById(item);
    }

    public void appendLog(ParamChangeLogItem log) {
        logs().insert(log);
    }

    private ParamMapper params() {
        ParamMapper mapper = paramMappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("参数中心不可用：未配置数据库（无 DataSource/ParamMapper）。"
                    + "参数读写必须连库，不能静默用默认值替代");
        }
        return mapper;
    }

    private ParamChangeLogMapper logs() {
        ParamChangeLogMapper mapper = logMappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("参数中心不可用：未配置数据库（无 DataSource/ParamChangeLogMapper）");
        }
        return mapper;
    }
}

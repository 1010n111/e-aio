package com.eaio.approval.application.dict;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.DictApi;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalDictInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ApprovalDictInitializer.class);

    private static final String TYPE_CODE = "approval.action";
    private static final List<ItemDefinition> ITEMS = List.of(
            new ItemDefinition("SUBMIT", "提交"),
            new ItemDefinition("APPROVE", "同意"),
            new ItemDefinition("REJECT", "驳回"),
            new ItemDefinition("TRANSFER", "转办"),
            new ItemDefinition("ADD_SIGN", "加签"),
            new ItemDefinition("WITHDRAW", "撤回"),
            new ItemDefinition("TERMINATE", "终止"),
            new ItemDefinition("URGE", "催办"));

    private final DictApi dictApi;

    public ApprovalDictInitializer(DictApi dictApi) {
        this.dictApi = dictApi;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            Set<String> existingValues = existingValues();
            if (existingValues == null) {
                try {
                    dictApi.add(new DictTypeSaveCmd(TYPE_CODE, "审批动作", "ENABLED", null, null));
                } catch (BusinessException ex) {
                    if (ex.getCode() != PlatformErrorCode.DICT_TYPE_NOT_FOUND.getCode()) {
                        throw ex;
                    }
                }
                existingValues = Set.of();
            }
            for (int i = 0; i < ITEMS.size(); i++) {
                ItemDefinition item = ITEMS.get(i);
                if (existingValues.contains(item.value())) {
                    continue;
                }
                try {
                    dictApi.addItem(new DictItemSaveCmd(TYPE_CODE, item.value(), item.label(),
                            (i + 1) * 10, "ENABLED", false, null, null));
                } catch (BusinessException ex) {
                    if (ex.getCode() != PlatformErrorCode.DICT_ITEM_DUPLICATED.getCode()) {
                        throw ex;
                    }
                }
            }
        } catch (RuntimeException ex) {
            log.error("初始化审批字典失败 typeCode={}", TYPE_CODE, ex);
        }
    }

    private Set<String> existingValues() {
        try {
            return dictApi.getItems(TYPE_CODE).stream()
                    .map(DictItemDTO::itemValue)
                    .collect(Collectors.toSet());
        } catch (BusinessException ex) {
            if (ex.getCode() == PlatformErrorCode.DICT_TYPE_NOT_FOUND.getCode()) {
                return null;
            }
            throw ex;
        }
    }

    private record ItemDefinition(String value, String label) {
    }
}

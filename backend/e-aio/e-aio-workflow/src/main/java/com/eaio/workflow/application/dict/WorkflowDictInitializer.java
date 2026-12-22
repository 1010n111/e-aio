package com.eaio.workflow.application.dict;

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
public class WorkflowDictInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkflowDictInitializer.class);

    private static final List<DictDefinition> DICTIONARIES = List.of(
            new DictDefinition("workflow.node.type", "流程节点类型", List.of(
                    new ItemDefinition("START", "开始"),
                    new ItemDefinition("USER_TASK", "用户任务"),
                    new ItemDefinition("EXCLUSIVE_GATEWAY", "排他网关"),
                    new ItemDefinition("PARALLEL_GATEWAY", "并行网关"),
                    new ItemDefinition("SUB_PROCESS", "子流程"),
                    new ItemDefinition("END", "结束"))),
            new DictDefinition("workflow.task.status", "流程任务状态", List.of(
                    new ItemDefinition("PENDING", "待处理"),
                    new ItemDefinition("COMPLETED", "已完成"),
                    new ItemDefinition("CANCELLED", "已取消"))),
            new DictDefinition("workflow.instance.status", "流程实例状态", List.of(
                    new ItemDefinition("RUNNING", "运行中"),
                    new ItemDefinition("SUSPENDED", "已挂起"),
                    new ItemDefinition("COMPLETED", "已完成"),
                    new ItemDefinition("TERMINATED", "已终止"),
                    new ItemDefinition("WITHDRAWN", "已撤回"))),
            new DictDefinition("workflow.multi_instance.mode", "多实例模式", List.of(
                    new ItemDefinition("NONE", "单任务"),
                    new ItemDefinition("ALL", "会签"),
                    new ItemDefinition("ANY", "或签"))),
            new DictDefinition("workflow.timeout.action", "超时动作", List.of(
                    new ItemDefinition("REMIND", "超时提醒"),
                    new ItemDefinition("ESCALATE", "超时升级"))));

    private final DictApi dictApi;

    public WorkflowDictInitializer(DictApi dictApi) {
        this.dictApi = dictApi;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (DictDefinition dictionary : DICTIONARIES) {
            try {
                initialize(dictionary);
            } catch (RuntimeException ex) {
                log.error("初始化工作流字典失败 typeCode={}", dictionary.typeCode(), ex);
            }
        }
    }

    private void initialize(DictDefinition dictionary) {
        Set<String> existingValues = existingValues(dictionary.typeCode());
        if (existingValues == null) {
            try {
                dictApi.add(new DictTypeSaveCmd(dictionary.typeCode(), dictionary.typeName(), "ENABLED", null, null));
            } catch (BusinessException ex) {
                if (ex.getCode() != PlatformErrorCode.DICT_TYPE_NOT_FOUND.getCode()) {
                    throw ex;
                }
            }
            existingValues = Set.of();
        }
        List<ItemDefinition> items = dictionary.items();
        for (int i = 0; i < items.size(); i++) {
            ItemDefinition item = items.get(i);
            if (existingValues.contains(item.value())) {
                continue;
            }
            try {
                dictApi.addItem(new DictItemSaveCmd(dictionary.typeCode(), item.value(), item.label(),
                        (i + 1) * 10, "ENABLED", false, null, null));
            } catch (BusinessException ex) {
                if (ex.getCode() != PlatformErrorCode.DICT_ITEM_DUPLICATED.getCode()) {
                    throw ex;
                }
            }
        }
    }

    private Set<String> existingValues(String typeCode) {
        try {
            return dictApi.getItems(typeCode).stream()
                    .map(DictItemDTO::itemValue)
                    .collect(Collectors.toSet());
        } catch (BusinessException ex) {
            if (ex.getCode() == PlatformErrorCode.DICT_TYPE_NOT_FOUND.getCode()) {
                return null;
            }
            throw ex;
        }
    }

    private record DictDefinition(String typeCode, String typeName, List<ItemDefinition> items) {
    }

    private record ItemDefinition(String value, String label) {
    }
}

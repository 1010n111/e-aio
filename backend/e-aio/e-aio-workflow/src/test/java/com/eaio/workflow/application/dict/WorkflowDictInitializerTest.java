package com.eaio.workflow.application.dict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.DictApi;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WorkflowDictInitializerTest {

    private final DictApi dictApi = mock(DictApi.class);
    private final WorkflowDictInitializer initializer = new WorkflowDictInitializer(dictApi);

    @Test
    @DisplayName("首次启动写入 5 个工作流字典及全部枚举项")
    void createsAllFiveDictionariesWithExpectedItems() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));

        initializer.run(null);

        ArgumentCaptor<DictTypeSaveCmd> typeCaptor = ArgumentCaptor.forClass(DictTypeSaveCmd.class);
        verify(dictApi, times(5)).add(typeCaptor.capture());
        assertThat(typeCaptor.getAllValues().stream().map(DictTypeSaveCmd::typeCode).toList())
                .containsExactly("workflow.node.type", "workflow.task.status", "workflow.instance.status",
                        "workflow.multi_instance.mode", "workflow.timeout.action");
        assertThat(typeCaptor.getAllValues()).allSatisfy(cmd -> {
            assertThat(cmd.typeName()).isNotBlank();
            assertThat(cmd.status()).isEqualTo("ENABLED");
        });

        ArgumentCaptor<DictItemSaveCmd> itemCaptor = ArgumentCaptor.forClass(DictItemSaveCmd.class);
        verify(dictApi, times(19)).addItem(itemCaptor.capture());
        Map<String, List<String>> items = new LinkedHashMap<>();
        for (DictItemSaveCmd cmd : itemCaptor.getAllValues()) {
            items.computeIfAbsent(cmd.typeCode(), key -> new ArrayList<>())
                    .add(cmd.itemValue() + "=" + cmd.itemLabel());
        }
        assertThat(items.get("workflow.node.type")).containsExactly(
                "START=开始", "USER_TASK=用户任务", "EXCLUSIVE_GATEWAY=排他网关",
                "PARALLEL_GATEWAY=并行网关", "SUB_PROCESS=子流程", "END=结束");
        assertThat(items.get("workflow.task.status")).containsExactly(
                "PENDING=待处理", "COMPLETED=已完成", "CANCELLED=已取消");
        assertThat(items.get("workflow.instance.status")).containsExactly(
                "RUNNING=运行中", "SUSPENDED=已挂起", "COMPLETED=已完成",
                "TERMINATED=已终止", "WITHDRAWN=已撤回");
        assertThat(items.get("workflow.multi_instance.mode")).containsExactly(
                "NONE=单任务", "ALL=会签", "ANY=或签");
        assertThat(items.get("workflow.timeout.action")).containsExactly(
                "REMIND=超时提醒", "ESCALATE=超时升级");
    }

    @Test
    @DisplayName("已存在类型与全部项时不重复写入")
    void skipsExistingTypeAndItems() {
        when(dictApi.getItems("workflow.node.type")).thenReturn(items("workflow.node.type",
                "START", "USER_TASK", "EXCLUSIVE_GATEWAY", "PARALLEL_GATEWAY", "SUB_PROCESS", "END"));
        when(dictApi.getItems("workflow.task.status")).thenReturn(items("workflow.task.status",
                "PENDING", "COMPLETED", "CANCELLED"));
        when(dictApi.getItems("workflow.instance.status")).thenReturn(items("workflow.instance.status",
                "RUNNING", "SUSPENDED", "COMPLETED", "TERMINATED", "WITHDRAWN"));
        when(dictApi.getItems("workflow.multi_instance.mode")).thenReturn(items("workflow.multi_instance.mode",
                "NONE", "ALL", "ANY"));
        when(dictApi.getItems("workflow.timeout.action")).thenReturn(items("workflow.timeout.action",
                "REMIND", "ESCALATE"));

        initializer.run(null);

        verify(dictApi, never()).add(any(DictTypeSaveCmd.class));
        verify(dictApi, never()).addItem(any(DictItemSaveCmd.class));
    }

    @Test
    @DisplayName("部分已存在时只补缺失项")
    void addsOnlyMissingItems() {
        when(dictApi.getItems("workflow.task.status")).thenReturn(List.of(
                new DictItemDTO(1L, "workflow.task.status", "PENDING", "待处理", 10, "ENABLED", false, null, 0)));

        initializer.run(null);

        verify(dictApi, never()).add(any(DictTypeSaveCmd.class));
        ArgumentCaptor<DictItemSaveCmd> itemCaptor = ArgumentCaptor.forClass(DictItemSaveCmd.class);
        verify(dictApi, times(18)).addItem(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues().stream()
                .filter(cmd -> "workflow.task.status".equals(cmd.typeCode()))
                .map(DictItemSaveCmd::itemValue).toList())
                .containsExactly("COMPLETED", "CANCELLED");
    }

    @Test
    @DisplayName("并发创建或重复执行导致重复码时继续补齐缺失项")
    void toleratesDuplicateCodesFromConcurrentCreation() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));
        doThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型编码已存在"))
                .doReturn(null).when(dictApi).add(any(DictTypeSaveCmd.class));
        doThrow(new BusinessException(PlatformErrorCode.DICT_ITEM_DUPLICATED, "字典项值重复"))
                .doReturn(null).when(dictApi).addItem(any(DictItemSaveCmd.class));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();

        verify(dictApi, times(5)).add(any(DictTypeSaveCmd.class));
        verify(dictApi, times(19)).addItem(any(DictItemSaveCmd.class));
    }

    @Test
    @DisplayName("单个字典失败只记录日志并继续初始化后续字典")
    void failureDoesNotBlockOtherDictionaries() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));
        doThrow(new IllegalStateException("db down"))
                .doReturn(null).when(dictApi).add(any(DictTypeSaveCmd.class));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();

        ArgumentCaptor<DictTypeSaveCmd> typeCaptor = ArgumentCaptor.forClass(DictTypeSaveCmd.class);
        verify(dictApi, times(5)).add(typeCaptor.capture());
        assertThat(typeCaptor.getAllValues().get(0).typeCode()).isEqualTo("workflow.node.type");
        ArgumentCaptor<DictItemSaveCmd> itemCaptor = ArgumentCaptor.forClass(DictItemSaveCmd.class);
        verify(dictApi, times(13)).addItem(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues()).noneMatch(cmd -> "workflow.node.type".equals(cmd.typeCode()));
    }

    private static List<DictItemDTO> items(String typeCode, String... values) {
        List<DictItemDTO> result = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            result.add(new DictItemDTO(i + 1L, typeCode, values[i], values[i], (i + 1) * 10,
                    "ENABLED", false, null, 0));
        }
        return result;
    }
}

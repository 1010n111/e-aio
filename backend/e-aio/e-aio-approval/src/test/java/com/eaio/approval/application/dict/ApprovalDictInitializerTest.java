package com.eaio.approval.application.dict;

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
import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.DictApi;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ApprovalDictInitializerTest {

    private final DictApi dictApi = mock(DictApi.class);
    private final ApprovalDictInitializer initializer = new ApprovalDictInitializer(dictApi);

    @Test
    @DisplayName("首次启动写入 approval.action 字典及全部审批动作项")
    void createsApprovalActionDictionaryWithExpectedItems() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));

        initializer.run(null);

        ArgumentCaptor<DictTypeSaveCmd> typeCaptor = ArgumentCaptor.forClass(DictTypeSaveCmd.class);
        verify(dictApi).add(typeCaptor.capture());
        assertThat(typeCaptor.getValue().typeCode()).isEqualTo("approval.action");
        assertThat(typeCaptor.getValue().typeName()).isNotBlank();
        assertThat(typeCaptor.getValue().status()).isEqualTo("ENABLED");

        ArgumentCaptor<DictItemSaveCmd> itemCaptor = ArgumentCaptor.forClass(DictItemSaveCmd.class);
        verify(dictApi, times(8)).addItem(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues().stream()
                .map(cmd -> cmd.typeCode() + ":" + cmd.itemValue() + "=" + cmd.itemLabel()).toList())
                .containsExactly(
                        "approval.action:SUBMIT=提交", "approval.action:APPROVE=同意",
                        "approval.action:REJECT=驳回", "approval.action:TRANSFER=转办",
                        "approval.action:ADD_SIGN=加签", "approval.action:WITHDRAW=撤回",
                        "approval.action:TERMINATE=终止", "approval.action:URGE=催办");
    }

    @Test
    @DisplayName("已存在类型与全部项时不重复写入")
    void skipsExistingTypeAndItems() {
        when(dictApi.getItems("approval.action")).thenReturn(items(
                "SUBMIT", "APPROVE", "REJECT", "TRANSFER", "ADD_SIGN", "WITHDRAW", "TERMINATE", "URGE"));

        initializer.run(null);

        verify(dictApi, never()).add(any(DictTypeSaveCmd.class));
        verify(dictApi, never()).addItem(any(DictItemSaveCmd.class));
    }

    @Test
    @DisplayName("部分已存在时只补缺失项")
    void addsOnlyMissingItems() {
        when(dictApi.getItems("approval.action")).thenReturn(List.of(
                new DictItemDTO(1L, "approval.action", "SUBMIT", "提交", 10, "ENABLED", false, null, 0)));

        initializer.run(null);

        verify(dictApi, never()).add(any(DictTypeSaveCmd.class));
        ArgumentCaptor<DictItemSaveCmd> itemCaptor = ArgumentCaptor.forClass(DictItemSaveCmd.class);
        verify(dictApi, times(7)).addItem(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues().stream().map(DictItemSaveCmd::itemValue).toList())
                .containsExactly("APPROVE", "REJECT", "TRANSFER", "ADD_SIGN", "WITHDRAW", "TERMINATE", "URGE");
    }

    @Test
    @DisplayName("重复执行或并发创建导致重复码时继续执行")
    void toleratesDuplicateCodesFromConcurrentCreation() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));
        doThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型编码已存在"))
                .when(dictApi).add(any(DictTypeSaveCmd.class));
        doThrow(new BusinessException(PlatformErrorCode.DICT_ITEM_DUPLICATED, "字典项值重复"))
                .when(dictApi).addItem(any(DictItemSaveCmd.class));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();

        verify(dictApi).add(any(DictTypeSaveCmd.class));
        verify(dictApi, times(8)).addItem(any(DictItemSaveCmd.class));
    }

    @Test
    @DisplayName("初始化失败不阻断应用启动")
    void failureDoesNotBlockStartup() {
        when(dictApi.getItems(anyString()))
                .thenThrow(new BusinessException(PlatformErrorCode.DICT_TYPE_NOT_FOUND, "字典类型不存在"));
        doThrow(new IllegalStateException("db down"))
                .when(dictApi).add(any(DictTypeSaveCmd.class));

        assertThatCode(() -> initializer.run(null)).doesNotThrowAnyException();
    }

    private static List<DictItemDTO> items(String... values) {
        List<DictItemDTO> result = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            result.add(new DictItemDTO(i + 1L, "approval.action", values[i], values[i], (i + 1) * 10,
                    "ENABLED", false, null, 0));
        }
        return result;
    }
}

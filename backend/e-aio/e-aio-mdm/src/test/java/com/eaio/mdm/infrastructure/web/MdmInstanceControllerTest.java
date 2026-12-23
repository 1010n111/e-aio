package com.eaio.mdm.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataIdCmd;
import com.eaio.mdm.api.dto.MasterDataInstanceIdCmd;
import com.eaio.mdm.api.dto.MasterDataLifecycleCmd;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataSubmitCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateResultDTO;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MdmInstanceControllerTest {

    @Mock
    private MdmInstanceService instanceService;

    @InjectMocks
    private MdmInstanceController controller;

    private static MasterDataDTO dto(String idCard) {
        Map<String, Object> attrs = new LinkedHashMap<>();
        if (idCard != null) {
            attrs.put("idCard", idCard);
        }
        attrs.put("open", "x");
        return new MasterDataDTO(1L, "material", "MAT-1", "螺栓", null, 1L, MdVisibility.GLOBAL,
                MdInstanceStatus.ACTIVE, attrs, 1, null, Instant.parse("2026-12-23T00:00:00Z"), null);
    }

    private static MasterDataDTO masked() {
        return dto("******");
    }

    @Test
    @DisplayName("GetPage 对每条记录调用 maskSensitive 并保留分页元数据")
    void pageMasksEachRecord() {
        MasterDataDTO raw = dto("110101199001011234");
        MasterDataDTO masked = masked();
        MasterDataQuery query = new MasterDataQuery("material", null, null, null, null, null, null, null, 1, 10);
        when(instanceService.getPage(query)).thenReturn(PageResult.from(1, 10, 2, List.of(raw, raw)));
        when(instanceService.maskSensitive(any())).thenReturn(masked);

        PageResult<MasterDataDTO> result = controller.page(query);

        assertThat(result.getPageNum()).isEqualTo(1);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords()).hasSize(2).allSatisfy(record -> {
            assertThat(record.attributes()).containsEntry("idCard", "******").containsEntry("open", "x");
        });
        verify(instanceService, times(2)).maskSensitive(any());
    }

    @Test
    @DisplayName("GetPage 空页不调用 maskSensitive")
    void pageEmptyDoesNotMask() {
        when(instanceService.getPage(null)).thenReturn(PageResult.empty(1, 20));

        PageResult<MasterDataDTO> result = controller.page(null);

        assertThat(result.getRecords()).isEmpty();
        verify(instanceService, never()).maskSensitive(any());
    }

    @Test
    @DisplayName("Get/Add/Submit/Disable/Enable/Archive 返回脱敏后的 DTO")
    void detailAndLifecycleReturnMasked() {
        MasterDataDTO raw = dto("110101199001011234");
        MasterDataDTO masked = masked();

        when(instanceService.get(1L)).thenReturn(raw);
        when(instanceService.maskSensitive(raw)).thenReturn(masked);
        assertThat(controller.get(new MasterDataIdCmd(1L))).isSameAs(masked);

        MasterDataCreateCmd createCmd = new MasterDataCreateCmd("material", null, "螺栓", null,
                MdVisibility.GLOBAL, Map.of("idCard", "110101199001011234"), "r");
        when(instanceService.create(createCmd)).thenReturn(raw);
        assertThat(controller.add(createCmd)).isSameAs(masked);

        when(instanceService.submit(1L, "c")).thenReturn(raw);
        assertThat(controller.submit(new MasterDataSubmitCmd(1L, "c"))).isSameAs(masked);

        when(instanceService.disable(1L, "r")).thenReturn(raw);
        assertThat(controller.disable(new MasterDataLifecycleCmd(1L, "r"))).isSameAs(masked);

        when(instanceService.enable(1L)).thenReturn(raw);
        assertThat(controller.enable(new MasterDataInstanceIdCmd(1L))).isSameAs(masked);

        when(instanceService.archive(1L, "r")).thenReturn(raw);
        assertThat(controller.archive(new MasterDataLifecycleCmd(1L, "r"))).isSameAs(masked);

        verify(instanceService, times(6)).maskSensitive(raw);
    }

    @Test
    @DisplayName("Up 返回结果 DTO（无属性字段）不做二次脱敏")
    void updatePassesResultThrough() {
        MasterDataUpdateCmd cmd = new MasterDataUpdateCmd(1L, 1, "n", null, Map.of(), "r");
        MasterDataUpdateResultDTO result = new MasterDataUpdateResultDTO(9L, false, 1);
        when(instanceService.update(cmd)).thenReturn(result);

        assertThat(controller.update(cmd)).isSameAs(result);
        verify(instanceService, never()).maskSensitive(any());
    }

    @Test
    @DisplayName("History 由服务层脱敏后直通返回")
    void historyPassesThrough() {
        MasterDataHistoryDTO history = new MasterDataHistoryDTO(1L, 1L, "UPDATE", Map.of(),
                Map.of("attrs", Map.of("idCard", "******")), 1L, "r", Instant.parse("2026-12-23T00:00:00Z"));
        when(instanceService.history(1L)).thenReturn(List.of(history));

        assertThat(controller.history(new MasterDataIdCmd(1L))).containsExactly(history);
        verify(instanceService, never()).maskSensitive(any());
    }

    @Test
    @DisplayName("Del/DetectDuplicates/Merge 直通服务层")
    void deleteDetectMergeDelegate() {
        controller.delete(new MasterDataInstanceIdCmd(1L));
        verify(instanceService).delete(1L);

        DuplicateDetectCmd detectCmd = new DuplicateDetectCmd("material", null, null, "螺栓", Map.of(), true);
        when(instanceService.detectDuplicates(detectCmd))
                .thenReturn(List.of(new DuplicateCandidateDTO(2L, "MAT-2", "螺栓", "NAME", 0.9,
                        MdInstanceStatus.ACTIVE)));
        assertThat(controller.detectDuplicates(detectCmd)).hasSize(1);

        MasterDataMergeCmd mergeCmd = new MasterDataMergeCmd(1L, List.of(2L), false, "r");
        MasterDataMergeResultDTO mergeResult = new MasterDataMergeResultDTO(1L, List.of(2L), Map.of(2L, 1L), null,
                true);
        when(instanceService.merge(mergeCmd)).thenReturn(mergeResult);
        assertThat(controller.merge(mergeCmd)).isSameAs(mergeResult);
    }
}

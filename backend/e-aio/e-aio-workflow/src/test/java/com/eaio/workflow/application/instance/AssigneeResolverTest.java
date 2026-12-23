package com.eaio.workflow.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.instance.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class AssigneeResolverTest {

    private final ObjectProvider<UserApi> userProvider = mock(ObjectProvider.class);
    private final ObjectProvider<OrgApi> orgProvider = mock(ObjectProvider.class);
    private final ObjectProvider<DirectoryApi> directoryProvider = mock(ObjectProvider.class);
    private final ObjectProvider<SoDCheckApi> sodProvider = mock(ObjectProvider.class);
    private final UserApi userApi = mock(UserApi.class);
    private final OrgApi orgApi = mock(OrgApi.class);
    private final DirectoryApi directoryApi = mock(DirectoryApi.class);
    private final SoDCheckApi sodApi = mock(SoDCheckApi.class);

    private final AssigneeResolver resolver = new AssigneeResolver(userProvider, orgProvider,
            directoryProvider, sodProvider);

    private ProcessInstance instance;

    @BeforeEach
    void setUp() {
        when(userProvider.getIfAvailable()).thenReturn(userApi);
        when(orgProvider.getIfAvailable()).thenReturn(orgApi);
        when(directoryProvider.getIfAvailable()).thenReturn(directoryApi);
        when(sodProvider.getIfAvailable()).thenReturn(sodApi);
        instance = new ProcessInstance();
        instance.setInitiatorId(11L);
        instance.setOrgId(100L);
    }

    private ProcessNode node(String type, String config, String sodCode) {
        ProcessNode node = new ProcessNode();
        node.setNodeKey("approve");
        node.setAssigneeType(type);
        node.setAssigneeConfig(config);
        node.setSodPermissionCode(sodCode);
        return node;
    }

    private void stubActive(long userId, String status) {
        when(userApi.get(userId)).thenReturn(Optional.of(new UserDTO(userId, "u" + userId, "nick" + userId,
                "name" + userId, null, null, null, status, false, false, null, null, null, List.of(), List.of())));
    }

    @Test
    @DisplayName("INITIATOR 返回发起人并写入解析详情")
    void resolvesInitiator() {
        stubActive(11L, "ACTIVE");
        AssigneeResolver.Resolution resolution = resolver.resolveDetailed(instance, node("INITIATOR", null, null));

        assertThat(resolution.assigneeType()).isEqualTo("INITIATOR");
        assertThat(resolution.assigned()).containsExactly(11L);
        assertThat(resolution.candidates()).containsExactly(11L);
        assertThat(resolution.excluded()).isEmpty();
    }

    @Test
    @DisplayName("ORG_MANAGER 按 levelsUp 取组织负责人，停用时继续向上")
    void resolvesOrgManager() {
        stubActive(21L, "ACTIVE");
        stubActive(22L, "DISABLED");
        when(orgApi.get(100L)).thenReturn(Optional.of(orgNode(100L, 200L, 21L)));
        when(orgApi.get(200L)).thenReturn(Optional.of(orgNode(200L, 300L, 22L)));
        when(orgApi.get(300L)).thenReturn(Optional.of(orgNode(300L, null, 21L)));

        ProcessNode node = node("ORG_MANAGER", "{\"levelsUp\":1}", null);
        assertThat(resolver.resolveDetailed(instance, node).assigned()).containsExactly(21L);

        ProcessNode twoLevels = node("ORG_MANAGER", "{\"levelsUp\":2}", null);
        assertThat(resolver.resolveDetailed(instance, twoLevels).assigned()).containsExactly(21L);
    }

    @Test
    @DisplayName("USER 过滤停用用户并去重保序")
    void resolvesUsersActiveAndDeduped() {
        stubActive(31L, "ACTIVE");
        stubActive(32L, "DISABLED");
        stubActive(33L, "ACTIVE");

        ProcessNode node = node("USER", "{\"userIds\":[31,32,33,31]}", null);
        AssigneeResolver.Resolution resolution = resolver.resolveDetailed(instance, node);

        assertThat(resolution.candidates()).containsExactly(31L, 33L);
        assertThat(resolution.assigned()).containsExactly(31L, 33L);
    }

    @Test
    @DisplayName("无启用候选人时返回可识别业务错误 23012")
    void noEligibleCandidateError() {
        stubActive(31L, "DISABLED");
        ProcessNode node = node("USER", "{\"userIds\":[31]}", null);

        assertThatThrownBy(() -> resolver.resolveDetailed(instance, node))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23012))
                .hasMessageContaining("无可选审批人");
    }

    @Test
    @DisplayName("SoD 命中候选被剔除并记录 excluded，未命中者继续分配")
    void sodExcludesCandidate() {
        stubActive(31L, "ACTIVE");
        stubActive(32L, "ACTIVE");
        when(sodApi.check(31L, List.of("finance:payment:approve")))
                .thenReturn(new SoDCheckResultDTO(false, List.of()));
        when(sodApi.check(32L, List.of("finance:payment:approve")))
                .thenReturn(new SoDCheckResultDTO(true, List.of()));

        ProcessNode node = node("USER", "{\"userIds\":[31,32]}", "finance:payment:approve");
        AssigneeResolver.Resolution resolution = resolver.resolveDetailed(instance, node);

        assertThat(resolution.candidates()).containsExactly(31L, 32L);
        assertThat(resolution.assigned()).containsExactly(32L);
        assertThat(resolution.excluded()).containsExactly(31L);
    }

    @Test
    @DisplayName("全部候选命中 SoD 时返回冲突错误 23013")
    void sodAllExcludedError() {
        stubActive(31L, "ACTIVE");
        when(sodApi.check(31L, List.of("finance:payment:approve")))
                .thenReturn(new SoDCheckResultDTO(false, List.of()));

        ProcessNode node = node("USER", "{\"userIds\":[31]}", "finance:payment:approve");

        assertThatThrownBy(() -> resolver.resolveDetailed(instance, node))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23013))
                .hasMessageContaining("SoD");
    }

    @Test
    @DisplayName("未配置 SoD 时不调用校验接口")
    void noSodSkipsCheck() {
        stubActive(31L, "ACTIVE");
        ProcessNode node = node("USER", "{\"userIds\":[31]}", null);

        assertThat(resolver.resolveDetailed(instance, node).assigned()).containsExactly(31L);
    }

    @Test
    @DisplayName("ROLE 按组织范围委托 iam 目录并剔除停用用户")
    void resolvesRoleCandidatesInOrgSubtree() {
        stubActive(41L, "ACTIVE");
        stubActive(42L, "DISABLED");
        stubActive(43L, "ACTIVE");
        when(directoryApi.listUserIdsByRole("FINANCE_MANAGER", 100L, true))
                .thenReturn(List.of(41L, 42L, 43L, 41L));

        ProcessNode node = node("ROLE", "{\"roleCode\":\"FINANCE_MANAGER\",\"orgScope\":\"ORG_SUBTREE\"}", null);
        AssigneeResolver.Resolution resolution = resolver.resolveDetailed(instance, node);

        assertThat(resolution.assigneeType()).isEqualTo("ROLE");
        assertThat(resolution.candidates()).containsExactly(41L, 43L);
        assertThat(resolution.assigned()).containsExactly(41L, 43L);
    }

    @Test
    @DisplayName("ROLE GROUP 范围取根组织并包含子树，空结果返回 23012")
    void resolvesRoleAtGroupScope() {
        when(orgApi.get(100L)).thenReturn(Optional.of(orgNode(100L, 200L, null)));
        when(orgApi.get(200L)).thenReturn(Optional.of(orgNode(200L, null, null)));
        stubActive(51L, "ACTIVE");
        when(directoryApi.listUserIdsByRole("HR", 200L, true)).thenReturn(List.of(51L));

        ProcessNode node = node("ROLE", "{\"roleCode\":\"HR\",\"orgScope\":\"GROUP\"}", null);
        assertThat(resolver.resolveDetailed(instance, node).assigned()).containsExactly(51L);

        stubActive(52L, "DISABLED");
        when(directoryApi.listUserIdsByRole("HR", 200L, true)).thenReturn(List.of(52L));
        assertThatThrownBy(() -> resolver.resolveDetailed(instance, node))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23012));
    }

    @Test
    @DisplayName("POSITION_LEVEL 按组织范围与最低职级委托 iam 目录")
    void resolvesPositionLevelCandidates() {
        stubActive(61L, "ACTIVE");
        stubActive(62L, "ACTIVE");
        when(directoryApi.listUserIdsByPositionLevel(100L, false, (short) 3)).thenReturn(List.of(61L, 62L));

        ProcessNode node = node("POSITION_LEVEL", "{\"minLevel\":3,\"orgScope\":\"ORG\"}", null);
        AssigneeResolver.Resolution resolution = resolver.resolveDetailed(instance, node);

        assertThat(resolution.assigneeType()).isEqualTo("POSITION_LEVEL");
        assertThat(resolution.candidates()).containsExactly(61L, 62L);

        when(directoryApi.listUserIdsByPositionLevel(100L, false, (short) 3)).thenReturn(List.of());
        assertThatThrownBy(() -> resolver.resolveDetailed(instance, node))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(23012));
    }

    private static OrgNodeDTO orgNode(long id, Long parentId, Long managerId) {
        return new OrgNodeDTO(id, "org" + id, "org" + id, "org" + id, "DEPT", parentId, "/" + id, 1,
                "ACTIVE", managerId, 0);
    }
}

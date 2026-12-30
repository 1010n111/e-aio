package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbChangeStatusCmd;
import com.eaio.oa.api.dto.KbSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KbServiceTest {

    @BeforeAll
    static void initLambdaCache() {
        KbLambdaCache.init();
    }

    private KbMapper kbMapper;
    private IdGenerator idGenerator;
    private TenantCtxProvider tenantCtxProvider;
    private OaAuditSupport auditSupport;
    private KbService service;

    @BeforeEach
    void setUp() {
        kbMapper = mock(KbMapper.class);
        idGenerator = mock(IdGenerator.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        auditSupport = mock(OaAuditSupport.class);
        service = new KbService(kbMapper, idGenerator, tenantCtxProvider, auditSupport);
        when(tenantCtxProvider.current()).thenReturn(
                Optional.of(new TenantContext(100L, "u", 1L, "/", false, "s", 0)));
    }

    @Test
    void createAppliesDefaultsAndContext() {
        when(idGenerator.nextId()).thenReturn(55L);

        var dto = service.save(new KbSaveCmd(null, " 产品库 ", "描述", null));

        assertThat(dto.id()).isEqualTo(55L);
        assertThat(dto.visibility()).isEqualTo("ORG");
        assertThat(dto.status()).isEqualTo("ACTIVE");
        assertThat(dto.ownerId()).isEqualTo(100L);
        ArgumentCaptor<Kb> captor = ArgumentCaptor.forClass(Kb.class);
        verify(kbMapper).insert(captor.capture());
        Kb saved = captor.getValue();
        assertThat(saved.getOrgId()).isEqualTo(1L);
        assertThat(saved.getName()).isEqualTo("产品库");
    }

    @Test
    void createRejectsUnknownVisibility() {
        assertThatThrownBy(() -> service.save(new KbSaveCmd(null, "库", null, "SPECIFIED")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(10000);
        verify(kbMapper, never()).insert(any(Kb.class));
    }

    @Test
    void changeStatusRejectsIllegalValue() {
        assertThatThrownBy(() -> service.changeStatus(new KbChangeStatusCmd(1L, "ENABLED")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(10000);
        verify(kbMapper, never()).updateById(any(Kb.class));
    }

    @Test
    void changeStatusMissingKbRejected() {
        when(kbMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.changeStatus(new KbChangeStatusCmd(404L, "DISABLED")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_NOT_FOUND.getCode());
    }
}

package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.AccessGrantCmd;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.mapper.AccessGrantMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccessGrantServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AccessGrant.class);
    }

    @Test
    void grantCreatesActiveBusinessGrant() {
        AccessGrantMapper mapper = mock(AccessGrantMapper.class);
        when(mapper.selectOne(any())).thenReturn(null);
        AccessGrantServiceImpl service = new AccessGrantServiceImpl(mapper, new IdGenerator(1));
        Instant validTo = Instant.now().plusSeconds(24 * 3600);

        long id = service.grant(new AccessGrantCmd("APPROVAL_CROSS_ORG", 2002L, "finance:payment",
                "9001", List.of(10L, 20L), null, validTo));

        ArgumentCaptor<AccessGrant> captor = ArgumentCaptor.forClass(AccessGrant.class);
        verify(mapper).insert(captor.capture());
        AccessGrant saved = captor.getValue();
        assertEquals(id, saved.getId());
        assertEquals("ACTIVE", saved.getStatus());
        assertEquals("APPROVAL_CROSS_ORG", saved.getGrantType());
        assertEquals("9001", saved.getBusinessId());
        assertEquals("10,20", saved.getOrgIds());
        assertEquals(0L, saved.getGrantedBy());
        assertNotNull(saved.getValidFrom());
        assertEquals(validTo, saved.getValidTo());
    }

    @Test
    void grantRenewsExistingActiveGrantInPlace() {
        AccessGrantMapper mapper = mock(AccessGrantMapper.class);
        AccessGrant existing = new AccessGrant();
        existing.setId(55L);
        existing.setGranteeUserId(2002L);
        existing.setGrantType("APPROVAL_CROSS_ORG");
        existing.setResourceCode("finance:payment");
        existing.setBusinessId("9001");
        existing.setVersion(0);
        when(mapper.selectOne(any())).thenReturn(existing);
        AccessGrantServiceImpl service = new AccessGrantServiceImpl(mapper, new IdGenerator(1));
        Instant validTo = Instant.now().plusSeconds(48 * 3600);

        long id = service.grant(new AccessGrantCmd("APPROVAL_CROSS_ORG", 2002L, "finance:payment",
                "9001", List.of(), null, validTo));

        assertEquals(55L, id);
        assertEquals(validTo, existing.getValidTo());
        assertEquals(1, existing.getVersion());
        verify(mapper).updateById(existing);
        verify(mapper, never()).insert(any(AccessGrant.class));
    }

    @Test
    void grantRejectsMissingBusinessIdForCrossOrgGrant() {
        AccessGrantServiceImpl service = new AccessGrantServiceImpl(mock(AccessGrantMapper.class),
                new IdGenerator(1));
        BusinessException ex = assertThrows(BusinessException.class, () -> service.grant(
                new AccessGrantCmd("APPROVAL_CROSS_ORG", 2002L, "finance:payment", null,
                        List.of(), null, Instant.now().plusSeconds(3600))));
        assertEquals(IamErrorCode.ACCESS_GRANT_INVALID.getCode(), ex.getCode());
    }

    @Test
    void grantAllowsNullBusinessIdForTempDataScope() {
        AccessGrantMapper mapper = mock(AccessGrantMapper.class);
        when(mapper.selectOne(any())).thenReturn(null);
        AccessGrantServiceImpl service = new AccessGrantServiceImpl(mapper, new IdGenerator(1));

        long id = service.grant(new AccessGrantCmd("TEMP_DATA_SCOPE", 2002L, "finance:payment",
                null, List.of(10L), null, Instant.now().plusSeconds(3600)));

        assertTrue(id != 0);
        verify(mapper).insert(any(AccessGrant.class));
    }

    @Test
    void revokeMarksActiveGrantsRevoked() {
        AccessGrantMapper mapper = mock(AccessGrantMapper.class);
        when(mapper.update(any(), any())).thenReturn(2);
        AccessGrantServiceImpl service = new AccessGrantServiceImpl(mapper, new IdGenerator(1));

        assertEquals(2, service.revoke("finance:payment", "9001"));
    }
}

package com.eaio.iam.application.idp;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.iam.api.dto.SsoProviderDTO;
import com.eaio.iam.infrastructure.persistence.entity.SsoConfig;
import com.eaio.iam.infrastructure.persistence.mapper.LdapConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SsoConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.common.id.IdGenerator;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdpServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SsoConfig.class);
    }

    @Test
    void enabledSsoProvidersQueriesOnlyEnabledAndReturnsNoSecrets() {
        SsoConfigMapper ssoConfigMapper = mock(SsoConfigMapper.class);
        SsoConfig row = new SsoConfig();
        row.setCode("corp-oidc");
        row.setName("企业 OIDC");
        row.setProtocol("OIDC");
        row.setDomain("corp.example.com");
        row.setIssuerUri("https://idp.example.com");
        row.setClientId("public-client");
        row.setClientSecretCipher("secret-cipher");
        row.setMetadataXml("<xml/>");
        when(ssoConfigMapper.selectList(any())).thenReturn(List.of(row));

        IdpServiceImpl service = new IdpServiceImpl(ssoConfigMapper, mock(LdapConfigMapper.class),
                mock(SysUserMapper.class), mock(IdGenerator.class));
        List<SsoProviderDTO> providers = service.enabledSsoProviders();

        assertEquals(1, providers.size());
        assertEquals(new SsoProviderDTO("corp-oidc", "企业 OIDC", "OIDC", "corp.example.com"), providers.get(0));
        String json = providers.toString();
        assertTrue(!json.contains("secret-cipher") && !json.contains("<xml/>"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<SsoConfig>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(ssoConfigMapper).selectList(captor.capture());
        String segment = captor.getValue().getSqlSegment();
        assertTrue(segment.contains("deleted ="));
        assertTrue(segment.contains("enabled ="));
        assertTrue(segment.contains("protocol IN"));
        List<Object> params = List.copyOf(captor.getValue().getParamNameValuePairs().values());
        assertEquals(4, params.size());
        assertTrue(params.containsAll(List.of(false, true, "OIDC", "SAML2")));
    }
}

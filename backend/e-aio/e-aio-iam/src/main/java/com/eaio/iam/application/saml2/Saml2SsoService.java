package com.eaio.iam.application.saml2;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.core.Saml2ResponseValidatorResult;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2Authentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationToken;
import org.springframework.security.saml2.provider.service.authentication.Saml2PostAuthenticationRequest;
import org.springframework.security.saml2.provider.service.metadata.OpenSaml5MetadataResolver;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.Saml2MessageBinding;
import org.springframework.security.saml2.provider.service.web.authentication.OpenSaml5AuthenticationRequestResolver;
import org.springframework.stereotype.Service;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKeys;
import com.eaio.common.redis.RedisKit;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.SsoExchangeCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.application.auth.AuthnServiceImpl;
import com.eaio.iam.infrastructure.persistence.entity.SsoConfig;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.mapper.SsoConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class Saml2SsoService {

    private static final Duration STATE_TTL = Duration.ofMinutes(5);
    private static final Duration ASSERTION_TTL = Duration.ofMinutes(10);
    private static final Duration CODE_TTL = Duration.ofSeconds(60);
    private static final Set<String> ALLOWED_ATTRIBUTES = Set.of("nickname", "mobile", "email");
    private static final String SSO_SOURCE = "SSO";

    private final SsoConfigMapper ssoConfigMapper;
    private final SysUserMapper sysUserMapper;
    private final AuthnServiceImpl authnService;
    private final IdGenerator idGenerator;
    private final RedisKit redis;
    private final String env;
    private final String spEntityId;
    private final String baseUrl;
    private final String loginRedirect;
    private final boolean autoCreateUser;

    public Saml2SsoService(SsoConfigMapper ssoConfigMapper, SysUserMapper sysUserMapper,
                           AuthnServiceImpl authnService, IdGenerator idGenerator, RedisKit redis, Environment environment,
                           @Value("${eaio.iam.saml.sp-entity-id:urn:eaio:sp}") String spEntityId,
                           @Value("${eaio.iam.saml.base-url:http://localhost:8080}") String baseUrl,
                           @Value("${eaio.iam.saml.login-redirect:/#/login}") String loginRedirect,
                           @Value("${eaio.iam.idp.auto-create-user:false}") boolean autoCreateUser) {
        this.ssoConfigMapper = ssoConfigMapper;
        this.sysUserMapper = sysUserMapper;
        this.authnService = authnService;
        this.idGenerator = idGenerator;
        this.redis = redis;
        this.env = RedisKeys.envOf(environment.getProperty("eaio.env"), environment.getActiveProfiles());
        this.spEntityId = spEntityId;
        this.baseUrl = baseUrl;
        this.loginRedirect = loginRedirect;
        this.autoCreateUser = autoCreateUser;
    }

    public String metadata() {
        RelyingPartyRegistration registration = RelyingPartyRegistration.withRegistrationId("eaio")
                .entityId(spEntityId)
                .assertingPartyMetadata(details -> details.entityId("urn:eaio:idp")
                        .singleSignOnServiceLocation("urn:eaio:idp")
                        .singleSignOnServiceBinding(Saml2MessageBinding.POST))
                .assertionConsumerServiceLocation(baseUrl + "/api/saml2/acs")
                .assertionConsumerServiceBinding(Saml2MessageBinding.POST)
                .build();
        return new OpenSaml5MetadataResolver().resolve(registration);
    }

    public AuthnRedirect start(String configCode, HttpServletRequest request) {
        SsoConfig row = activeSamlConfig(configCode);
        RelyingPartyRegistration registration = registration(row);
        OpenSaml5AuthenticationRequestResolver resolver =
                new OpenSaml5AuthenticationRequestResolver((req, id) -> registration);
        resolver.setRequestMatcher(req -> true);
        var authnRequest = resolver.resolve(request);
        if (authnRequest == null || authnRequest.getId() == null || authnRequest.getRelayState() == null) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        State state = new State(row.getCode(), authnRequest.getId(), authnRequest.getRelayState(),
                authnRequest.getAuthenticationRequestUri(), authnRequest.getSamlRequest(),
                Instant.now().plus(STATE_TTL).toEpochMilli());
        redis.set(RedisKeys.of(env, "iam", "saml", "state", state.relayState()), state, STATE_TTL);
        boolean redirectBinding = authnRequest instanceof
                org.springframework.security.saml2.provider.service.authentication.Saml2RedirectAuthenticationRequest;
        return new AuthnRedirect(state.authenticationRequestUri(), authnRequest.getSamlRequest(),
                state.relayState(), redirectBinding);
    }

    public String acs(String samlResponse, String relayState) {
        if (samlResponse == null || samlResponse.isBlank() || relayState == null || relayState.isBlank()) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        String stateJson = redis.getAndDelete(RedisKeys.of(env, "iam", "saml", "state", relayState));
        if (stateJson == null) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        State state = JsonUtils.fromJson(stateJson, State.class);
        if (state == null || state.expiresAtMillis() < System.currentTimeMillis()) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        SsoConfig row = activeSamlConfig(state.configCode());
        RelyingPartyRegistration registration = registration(row);
        String authnRequestId = state.authnRequestId();
        var authnRequest = Saml2PostAuthenticationRequest.withRelyingPartyRegistration(registration)
                .id(authnRequestId)
                .samlRequest(state.samlRequest())
                .relayState(relayState)
                .build();
        AtomicReference<String> assertionId = new AtomicReference<>();
        OpenSaml5AuthenticationProvider provider = new OpenSaml5AuthenticationProvider();
        provider.setResponseValidator((token) -> {
            Saml2ResponseValidatorResult result = OpenSaml5AuthenticationProvider.createDefaultResponseValidator().convert(token);
            if (!result.hasErrors()) {
                result = new OpenSaml5AuthenticationProvider.InResponseToValidator().convert(token);
            }
            return result;
        });
        provider.setResponseAuthenticationConverter((token) -> {
            if (!token.getResponse().getAssertions().isEmpty()) {
                assertionId.set(token.getResponse().getAssertions().getFirst().getID());
            }
            return OpenSaml5AuthenticationProvider.createDefaultResponseAuthenticationConverter().convert(token);
        });
        Authentication authentication;
        try {
            String xml = new String(Base64.getMimeDecoder().decode(samlResponse), StandardCharsets.UTF_8);
            authentication = provider.authenticate(new Saml2AuthenticationToken(registration, xml, authnRequest));
        } catch (Exception ex) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID, ex);
        }
        if (!(authentication instanceof Saml2Authentication saml) || saml.getName() == null || saml.getName().isBlank()) {
            throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED);
        }
        String assertion = assertionId.get();
        if (assertion == null || assertion.isBlank()
                || !redis.setIfAbsent(RedisKeys.of(env, "iam", "saml", "assertion", assertion), "1", ASSERTION_TTL)) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        Map<String, String> mapping = parseMapping(row.getAttributeMapping());
        Saml2AuthenticatedPrincipal principal = (Saml2AuthenticatedPrincipal) saml.getPrincipal();
        SysUser user = findSsoUser(saml.getName());
        if (user == null) {
            if (!autoCreateUser && !Boolean.TRUE.equals(row.getAutoCreateUser())) {
                throw new BusinessException(IamErrorCode.IDP_BINDING_REQUIRED);
            }
            createPendingUser(row.getCode(), saml.getName(), principal, mapping);
            throw new BusinessException(IamErrorCode.IDP_BINDING_REQUIRED);
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(IamErrorCode.IDP_BINDING_REQUIRED);
        }
        syncAttributes(user, principal, mapping);
        String code = UUID.randomUUID().toString().replace("-", "");
        redis.set(RedisKeys.of(env, "iam", "sso", "code", code), new SsoCode(saml.getName()), CODE_TTL);
        return loginRedirect + (loginRedirect.contains("?") ? "&" : "?") + "ssoCode=" + code;
    }

    public TokenDTO exchangeSsoCode(SsoExchangeCmd cmd) {
        if (cmd == null || cmd.ssoCode() == null || cmd.ssoCode().isBlank()) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        String raw = redis.getAndDelete(RedisKeys.of(env, "iam", "sso", "code", cmd.ssoCode()));
        if (raw == null) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        SsoCode code = JsonUtils.fromJson(raw, SsoCode.class);
        if (code == null || code.nameId() == null || code.nameId().isBlank()) {
            throw new BusinessException(IamErrorCode.SSO_ASSERTION_INVALID);
        }
        SysUser user = findSsoUser(code.nameId());
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(IamErrorCode.IDP_BINDING_REQUIRED);
        }
        return authnService.issueSsoTokens(user);
    }

    public static RelyingPartyRegistration parseMetadata(String metadataXml, String code,
                                                         String entityId, String acsUrl) {
        if (metadataXml == null || metadataXml.isBlank()) {
            throw new BusinessException(IamErrorCode.SSO_CONFIG_INVALID);
        }
        try {
            RelyingPartyRegistration registration = RelyingPartyRegistrations.fromMetadata(
                    new ByteArrayInputStream(metadataXml.getBytes(StandardCharsets.UTF_8))).build();
            var asserting = registration.getAssertingPartyMetadata();
            if (asserting.getSingleSignOnServiceLocation() == null
                    || asserting.getVerificationX509Credentials().isEmpty()) {
                throw new BusinessException(IamErrorCode.SSO_CONFIG_INVALID);
            }
            return registration.mutate()
                    .registrationId(code)
                    .entityId(entityId)
                    .assertionConsumerServiceLocation(acsUrl)
                    .assertionConsumerServiceBinding(Saml2MessageBinding.POST)
                    .build();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(IamErrorCode.SSO_CONFIG_INVALID);
        }
    }

    private RelyingPartyRegistration registration(SsoConfig row) {
        return parseMetadata(row.getMetadataXml(), row.getCode(),
                row.getEntityId() == null || row.getEntityId().isBlank() ? spEntityId : row.getEntityId(),
                row.getAcsUrl());
    }

    private SsoConfig activeSamlConfig(String configCode) {
        if (configCode == null || configCode.isBlank()) {
            throw new BusinessException(IamErrorCode.SSO_CONFIG_INVALID);
        }
        SsoConfig row = ssoConfigMapper.selectOne(new LambdaQueryWrapper<SsoConfig>()
                .eq(SsoConfig::getCode, configCode)
                .eq(SsoConfig::getProtocol, "SAML2")
                .eq(SsoConfig::getEnabled, true)
                .eq(SsoConfig::getDeleted, false)
                .last("LIMIT 1"));
        if (row == null || row.getMetadataXml() == null || row.getMetadataXml().isBlank()) {
            throw new BusinessException(IamErrorCode.IDP_UNAVAILABLE);
        }
        return row;
    }

    private SysUser findSsoUser(String nameId) {
        return sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getSource, SSO_SOURCE)
                .eq(SysUser::getExternalId, nameId)
                .eq(SysUser::getDeleted, false)
                .last("LIMIT 1"));
    }

    private static Map<String, String> parseMapping(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        Map<String, Object> raw;
        try {
            raw = JsonUtils.toMap(json);
        } catch (Exception ex) {
            throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED);
        }
        if (raw == null) {
            throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED);
        }
        Map<String, String> mapping = new LinkedHashMap<>();
        for (var entry : raw.entrySet()) {
            if (!(entry.getValue() instanceof String attr)) {
                throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED);
            }
            if (ALLOWED_ATTRIBUTES.contains(entry.getKey())) {
                mapping.put(entry.getKey(), attr);
            }
        }
        return mapping;
    }

    private void syncAttributes(SysUser user, Saml2AuthenticatedPrincipal principal,
                                Map<String, String> mapping) {
        if (mapping.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (var entry : mapping.entrySet()) {
            String value = principal.getFirstAttribute(entry.getValue());
            if (value == null || value.isBlank()) {
                continue;
            }
            switch (entry.getKey()) {
                case "nickname" -> {
                    if (!value.equals(user.getNickname())) {
                        user.setNickname(value);
                        changed = true;
                    }
                }
                case "mobile" -> {
                    if (!value.equals(user.getMobile())) {
                        user.setMobile(value);
                        changed = true;
                    }
                }
                case "email" -> {
                    if (!value.equals(user.getEmail())) {
                        user.setEmail(value);
                        changed = true;
                    }
                }
                default -> {
                }
            }
        }
        if (changed && user.getId() != null) {
            user.setUpdatedAt(Instant.now());
            user.setUpdatedBy(user.getId());
            try {
                sysUserMapper.updateById(user);
            } catch (DataIntegrityViolationException ex) {
                throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED, ex);
            }
        }
    }

    private void createPendingUser(String configCode, String nameId, Saml2AuthenticatedPrincipal principal,
                                   Map<String, String> mapping) {
        Instant now = Instant.now();
        SysUser user = new SysUser();
        user.setId(idGenerator.nextId());
        user.setUsername("sso_" + configCode + "_" + sha256(nameId).substring(0, 16));
        user.setSource(SSO_SOURCE);
        user.setExternalId(nameId);
        user.setStatus("PENDING");
        user.setUserType("PERSON");
        user.setDeleted(false);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        syncAttributes(user, principal, mapping);
        try {
            sysUserMapper.insert(user);
        } catch (DataIntegrityViolationException ex) {
            if (findSsoUser(nameId) != null) {
                throw new BusinessException(IamErrorCode.IDP_BINDING_REQUIRED, ex);
            }
            throw new BusinessException(IamErrorCode.IDP_MAPPING_FAILED, ex);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    public record AuthnRedirect(String uri, String samlRequest, String relayState, boolean redirectBinding) {
    }

    private record State(String configCode, String authnRequestId, String relayState,
                          String authenticationRequestUri, String samlRequest, long expiresAtMillis) {
    }

    private record SsoCode(String nameId) {
    }
}

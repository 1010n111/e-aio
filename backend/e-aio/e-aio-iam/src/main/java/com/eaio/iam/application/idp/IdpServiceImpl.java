package com.eaio.iam.application.idp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.crypto.CryptUtils;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.IdpLdapDTO;
import com.eaio.iam.api.dto.IdpLdapSaveCmd;
import com.eaio.iam.api.dto.IdpLdapSyncResult;
import com.eaio.iam.api.dto.IdpSsoDTO;
import com.eaio.iam.api.dto.IdpSsoSaveCmd;
import com.eaio.iam.api.dto.SsoProviderDTO;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.saml2.Saml2SsoService;
import com.eaio.iam.infrastructure.persistence.entity.LdapConfig;
import com.eaio.iam.infrastructure.persistence.entity.SsoConfig;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.mapper.LdapConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SsoConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class IdpServiceImpl {

    private static final Logger LOG = LoggerFactory.getLogger(IdpServiceImpl.class);
    private static final Set<String> PROTOCOLS = Set.of("OIDC", "SAML2");
    private static final Set<String> SYNC_MODES = Set.of("ON_LOGIN", "SCHEDULED", "DISABLED");

    private final SsoConfigMapper ssoConfigMapper;
    private final LdapConfigMapper ldapConfigMapper;
    private final SysUserMapper sysUserMapper;
    private final IdGenerator idGenerator;

    public IdpServiceImpl(SsoConfigMapper ssoConfigMapper, LdapConfigMapper ldapConfigMapper,
                          SysUserMapper sysUserMapper, IdGenerator idGenerator) {
        this.ssoConfigMapper = ssoConfigMapper;
        this.ldapConfigMapper = ldapConfigMapper;
        this.sysUserMapper = sysUserMapper;
        this.idGenerator = idGenerator;
    }

    public List<IdpSsoDTO> listSso() {
        List<SsoConfig> rows = ssoConfigMapper.selectList(new LambdaQueryWrapper<SsoConfig>()
                .eq(SsoConfig::getDeleted, false)
                .orderByAsc(SsoConfig::getCode));
        List<IdpSsoDTO> result = new ArrayList<>();
        for (SsoConfig row : rows) {
            result.add(toSsoDto(row));
        }
        return result;
    }

    public List<SsoProviderDTO> enabledSsoProviders() {
        return ssoConfigMapper.selectList(new LambdaQueryWrapper<SsoConfig>()
                .eq(SsoConfig::getDeleted, false)
                .eq(SsoConfig::getEnabled, true)
                .in(SsoConfig::getProtocol, PROTOCOLS)
                .orderByAsc(SsoConfig::getCode))
                .stream()
                .map(row -> new SsoProviderDTO(row.getCode(), row.getName(), row.getProtocol(), row.getDomain()))
                .toList();
    }

    @Transactional
    public long saveSso(IdpSsoSaveCmd cmd) {
        if (cmd == null) {
            throw invalid("SSO 配置不能为空");
        }
        boolean adding = cmd.id() == null;
        SsoConfig row;
        if (adding) {
            row = new SsoConfig();
            row.setId(idGenerator.nextId());
            row.setAutoCreateUser(false);
            row.setEnabled(true);
        } else {
            row = requireSso(cmd.id());
        }
        row.setCode(normalizeRequired(cmd.code(), adding ? null : row.getCode(), "SSO 编码不能为空"));
        row.setName(normalizeRequired(cmd.name(), adding ? null : row.getName(), "SSO 名称不能为空"));
        String protocolRaw = normalizeRequired(cmd.protocol(), adding ? null : row.getProtocol(), "协议不能为空");
        String protocol = protocolRaw.toUpperCase(Locale.ROOT);
        row.setProtocol(protocol);
        if (cmd.issuer() != null) {
            row.setIssuerUri(trimToNull(cmd.issuer()));
        }
        if (cmd.clientId() != null) {
            row.setClientId(trimToNull(cmd.clientId()));
        }
        if (cmd.clientSecret() != null && !cmd.clientSecret().isBlank()) {
            row.setClientSecretCipher(CryptUtils.encryptWithConfiguredKey(cmd.clientSecret(), "v1"));
            row.setKid("v1");
        }
        if (cmd.entityId() != null) {
            row.setEntityId(trimToNull(cmd.entityId()));
        }
        if (cmd.acsUrl() != null) {
            row.setAcsUrl(trimToNull(cmd.acsUrl()));
        }
        if (cmd.metadataXml() != null) {
            row.setMetadataXml(trimToNull(cmd.metadataXml()));
        }
        if (cmd.scopes() != null) {
            row.setScopes(trimToNull(cmd.scopes()));
        }
        applyMapping(cmd.attributeMappingJson(), cmd.attributeMapping(), row.getAttributeMapping(), row::setAttributeMapping);
        if (cmd.autoCreateUser() != null) {
            row.setAutoCreateUser(cmd.autoCreateUser());
        }
        if (cmd.enabled() != null) {
            row.setEnabled(cmd.enabled());
        }
        validateSso(row);
        requireUniqueSsoCode(row.getCode(), row.getId());
        Instant now = Instant.now();
        Long operator = currentUserId();
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        if (adding) {
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            row.setVersion(0);
            row.setDeleted(false);
            ssoConfigMapper.insert(row);
        } else {
            ssoConfigMapper.updateById(row);
        }
        return row.getId();
    }

    @Transactional
    public void delSso(long id) {
        requireSso(id);
        long remaining = ssoConfigMapper.selectCount(new LambdaQueryWrapper<SsoConfig>()
                .eq(SsoConfig::getDeleted, false)
                .ne(SsoConfig::getId, id));
        if (remaining == 0) {
            long ssoUsers = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getSource, "SSO")
                    .eq(SysUser::getDeleted, false));
            if (ssoUsers > 0) {
                throw invalid("存在 SSO 来源用户，不可删除唯一的 SSO 配置");
            }
        }
        ssoConfigMapper.update(null, new LambdaUpdateWrapper<SsoConfig>()
                .eq(SsoConfig::getId, id)
                .set(SsoConfig::getDeleted, true)
                .set(SsoConfig::getUpdatedAt, Instant.now())
                .set(SsoConfig::getUpdatedBy, currentUserId()));
    }

    public Map<String, Object> testSso(long id) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        SsoConfig row = ssoConfigMapper.selectById(id);
        if (row == null || Boolean.TRUE.equals(row.getDeleted())) {
            result.put("ok", false);
            result.put("code", IamErrorCode.SSO_CONFIG_INVALID.getCode());
            result.put("message", "SSO 配置不存在");
            return result;
        }
        result.put("protocol", row.getProtocol());
        try {
            validateSso(row);
            result.put("ok", true);
            result.put("code", 0);
            result.put("message", "SSO 配置校验通过（未发起外部网络探测）");
        } catch (BusinessException ex) {
            result.put("ok", false);
            result.put("code", ex.getCode());
            result.put("message", ex.getMessage());
        }
        return result;
    }

    public List<IdpLdapDTO> listLdap() {
        List<LdapConfig> rows = ldapConfigMapper.selectList(new LambdaQueryWrapper<LdapConfig>()
                .eq(LdapConfig::getDeleted, false)
                .orderByAsc(LdapConfig::getCode));
        List<IdpLdapDTO> result = new ArrayList<>();
        for (LdapConfig row : rows) {
            result.add(toLdapDto(row));
        }
        return result;
    }

    @Transactional
    public long saveLdap(IdpLdapSaveCmd cmd) {
        if (cmd == null) {
            throw invalid("LDAP 配置不能为空");
        }
        boolean adding = cmd.id() == null;
        LdapConfig row;
        if (adding) {
            row = new LdapConfig();
            row.setId(idGenerator.nextId());
            row.setSyncMode("ON_LOGIN");
            row.setAutoCreateUser(false);
            row.setEnabled(true);
        } else {
            row = requireLdap(cmd.id());
        }
        row.setCode(normalizeRequired(cmd.code(), adding ? null : row.getCode(), "LDAP 编码不能为空"));
        row.setName(normalizeRequired(cmd.name(), adding ? null : row.getName(), "LDAP 名称不能为空"));
        row.setBaseDn(normalizeRequired(cmd.baseDn(), adding ? null : row.getBaseDn(), "baseDn 不能为空"));
        String url = buildLdapUrl(cmd, row.getUrl(), adding);
        row.setUrl(url);
        String filter = firstNonBlank(cmd.userFilter(), cmd.userDnPattern());
        if (filter != null) {
            row.setUserFilter(filter.trim());
        } else if (adding) {
            row.setUserFilter("(uid={0})");
        }
        if (cmd.bindDn() != null) {
            row.setBindDn(trimToNull(cmd.bindDn()));
        }
        if (cmd.bindPassword() != null && !cmd.bindPassword().isBlank()) {
            row.setBindPasswordCipher(CryptUtils.encryptWithConfiguredKey(cmd.bindPassword(), "v1"));
            row.setKid("v1");
        }
        applyMapping(cmd.attributeMappingJson(), cmd.attributeMapping(), row.getAttributeMapping(), row::setAttributeMapping);
        String syncMode = resolveSyncMode(cmd, row, adding);
        row.setSyncMode(syncMode);
        if (cmd.syncCron() != null) {
            row.setSyncCron(trimToNull(cmd.syncCron()));
        }
        if (cmd.enabled() != null) {
            row.setEnabled(cmd.enabled());
        }
        validateLdap(row);
        requireUniqueLdapCode(row.getCode(), row.getId());
        Instant now = Instant.now();
        Long operator = currentUserId();
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        if (adding) {
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            row.setVersion(0);
            row.setDeleted(false);
            ldapConfigMapper.insert(row);
        } else {
            ldapConfigMapper.updateById(row);
        }
        return row.getId();
    }

    @Transactional
    public void delLdap(long id) {
        requireLdap(id);
        ldapConfigMapper.update(null, new LambdaUpdateWrapper<LdapConfig>()
                .eq(LdapConfig::getId, id)
                .set(LdapConfig::getDeleted, true)
                .set(LdapConfig::getUpdatedAt, Instant.now())
                .set(LdapConfig::getUpdatedBy, currentUserId()));
    }

    public Map<String, Object> testLdap(long id) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        LdapConfig row = ldapConfigMapper.selectById(id);
        if (row == null || Boolean.TRUE.equals(row.getDeleted())) {
            result.put("ok", false);
            result.put("code", IamErrorCode.SSO_CONFIG_INVALID.getCode());
            result.put("message", "LDAP 配置不存在");
            return result;
        }
        result.put("url", row.getUrl());
        try {
            validateLdap(row);
            result.put("ok", true);
            result.put("code", 0);
            result.put("message", "LDAP 配置校验通过（未建立外部目录连接）");
        } catch (BusinessException ex) {
            result.put("ok", false);
            result.put("code", ex.getCode());
            result.put("message", ex.getMessage());
        }
        return result;
    }

    @Transactional
    public IdpLdapSyncResult syncLdap(long id) {
        Instant now = Instant.now();
        LdapConfig row = ldapConfigMapper.selectById(id);
        if (row == null || Boolean.TRUE.equals(row.getDeleted())) {
            throw invalid("LDAP 配置不存在");
        }
        try {
            validateLdap(row);
        } catch (BusinessException ex) {
            return new IdpLdapSyncResult(id, 0, 0, 0, 1, 0, ex.getMessage(), now);
        }
        if ("DISABLED".equals(row.getSyncMode())) {
            return new IdpLdapSyncResult(id, 0, 0, 0, 0, 1, "LDAP 同步已禁用", now);
        }
        ldapConfigMapper.update(null, new LambdaUpdateWrapper<LdapConfig>()
                .eq(LdapConfig::getId, id)
                .set(LdapConfig::getLastSyncAt, now)
                .set(LdapConfig::getUpdatedAt, now)
                .set(LdapConfig::getUpdatedBy, currentUserId()));
        LOG.info("LDAP sync requested without connector: id={}, url={}", id, row.getUrl());
        return new IdpLdapSyncResult(id, 0, 0, 0, 0, 0,
                "LDAP 目录同步未执行：当前构建未启用外部 LDAP 连接器", now);
    }

    private void validateSso(SsoConfig row) {
        String protocol = row.getProtocol();
        if (protocol == null || !PROTOCOLS.contains(protocol)) {
            throw invalid("协议必须为 OIDC 或 SAML2");
        }
        if ("OIDC".equals(protocol)) {
            if (row.getIssuerUri() == null || row.getIssuerUri().isBlank()) {
                throw invalid("OIDC 必须配置 issuer");
            }
            if (row.getClientId() == null || row.getClientId().isBlank()) {
                throw invalid("OIDC 必须配置 clientId");
            }
        } else {
            if (row.getEntityId() == null || row.getEntityId().isBlank()) {
                throw invalid("SAML2 必须配置 entityId");
            }
            if (row.getAcsUrl() == null || row.getAcsUrl().isBlank()) {
                throw invalid("SAML2 必须配置 acsUrl");
            }
            Saml2SsoService.parseMetadata(row.getMetadataXml(), row.getCode(), row.getEntityId(), row.getAcsUrl());
        }
        if (row.getAttributeMapping() != null && !row.getAttributeMapping().isBlank()) {
            parseMapping(row.getAttributeMapping());
        }
    }

    private void validateLdap(LdapConfig row) {
        if (row.getUrl() == null || !row.getUrl().startsWith("ldaps://")) {
            throw invalid("LDAP 必须使用 ldaps://");
        }
        if (row.getBaseDn() == null || row.getBaseDn().isBlank()) {
            throw invalid("LDAP baseDn 不能为空");
        }
        if (row.getUserFilter() == null || row.getUserFilter().isBlank()
                || !row.getUserFilter().contains("{0}")) {
            throw invalid("LDAP userFilter 必须包含 {0} 占位符");
        }
        if (row.getSyncMode() == null || !SYNC_MODES.contains(row.getSyncMode())) {
            throw invalid("LDAP syncMode 非法");
        }
        if ("SCHEDULED".equals(row.getSyncMode())
                && (row.getSyncCron() == null || row.getSyncCron().isBlank())) {
            throw invalid("SCHEDULED 模式必须配置 syncCron");
        }
        if (row.getAttributeMapping() != null && !row.getAttributeMapping().isBlank()) {
            parseMapping(row.getAttributeMapping());
        }
    }

    private String buildLdapUrl(IdpLdapSaveCmd cmd, String existingUrl, boolean adding) {
        if (cmd.host() != null && !cmd.host().isBlank()) {
            String host = cmd.host().trim();
            boolean useSsl = cmd.useSsl() == null || cmd.useSsl();
            String url;
            if (host.startsWith("ldap://") || host.startsWith("ldaps://")) {
                url = host;
            } else {
                String scheme = useSsl ? "ldaps://" : "ldap://";
                String portPart = "";
                if (cmd.port() != null && !host.contains(":")) {
                    portPart = ":" + cmd.port();
                }
                url = scheme + host + portPart;
            }
            if (!url.startsWith("ldaps://")) {
                throw invalid("LDAP 必须使用 ldaps://");
            }
            return url;
        }
        if (adding || existingUrl == null || existingUrl.isBlank()) {
            throw invalid("LDAP host 不能为空");
        }
        return existingUrl;
    }

    private String resolveSyncMode(IdpLdapSaveCmd cmd, LdapConfig row, boolean adding) {
        if (cmd.syncEnabled() != null) {
            if (!cmd.syncEnabled()) {
                return "DISABLED";
            }
            String cron = cmd.syncCron() != null ? trimToNull(cmd.syncCron()) : row.getSyncCron();
            return cron != null && !cron.isBlank() ? "SCHEDULED" : "ON_LOGIN";
        }
        if (cmd.syncCron() != null) {
            return trimToNull(cmd.syncCron()) != null ? "SCHEDULED" : "ON_LOGIN";
        }
        String existing = row.getSyncMode();
        if (existing == null || existing.isBlank()) {
            return adding ? "ON_LOGIN" : "ON_LOGIN";
        }
        return existing;
    }

    private void applyMapping(String mappingJson, Map<String, Object> mappingMap,
                              String existing, java.util.function.Consumer<String> setter) {
        if (mappingJson != null) {
            String json = trimToNull(mappingJson);
            if (json != null) {
                parseMapping(json);
            }
            setter.accept(json);
        } else if (mappingMap != null) {
            setter.accept(JsonUtils.toJson(mappingMap));
        } else if (existing != null) {
            setter.accept(existing);
        }
    }

    private Map<String, Object> parseMapping(String json) {
        try {
            return JsonUtils.toMap(json);
        } catch (JsonException ex) {
            throw invalid("属性映射 JSON 非法");
        }
    }

    private Map<String, Object> mappingOrNull(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.toMap(json);
        } catch (JsonException ex) {
            LOG.warn("Stored idp attribute mapping is invalid JSON");
            return null;
        }
    }

    private IdpSsoDTO toSsoDto(SsoConfig row) {
        return new IdpSsoDTO(row.getId(), row.getCode(), row.getName(), row.getProtocol(),
                row.getIssuerUri(), row.getClientId(), null, null, null, null, null,
                row.getEntityId(), row.getAcsUrl(), row.getScopes(), row.getAttributeMapping(),
                Boolean.TRUE.equals(row.getAutoCreateUser()), Boolean.TRUE.equals(row.getEnabled()),
                false, null, mappingOrNull(row.getAttributeMapping()), row.getMetadataXml());
    }

    private IdpLdapDTO toLdapDto(LdapConfig row) {
        String url = row.getUrl();
        boolean useSsl = url != null && url.startsWith("ldaps://");
        String host = null;
        Integer port = null;
        if (url != null) {
            String rest = url;
            int scheme = rest.indexOf("://");
            if (scheme >= 0) {
                rest = rest.substring(scheme + 3);
            }
            int slash = rest.indexOf('/');
            if (slash >= 0) {
                rest = rest.substring(0, slash);
            }
            if (rest.startsWith("[")) {
                int end = rest.indexOf(']');
                if (end > 0) {
                    host = rest.substring(1, end);
                    if (end + 2 < rest.length() && rest.charAt(end + 1) == ':') {
                        port = parseIntOrNull(rest.substring(end + 2));
                    }
                } else {
                    host = rest;
                }
            } else {
                int colon = rest.lastIndexOf(':');
                if (colon > 0 && rest.indexOf(':') == colon) {
                    host = rest.substring(0, colon);
                    port = parseIntOrNull(rest.substring(colon + 1));
                } else {
                    host = rest;
                }
            }
        }
        return new IdpLdapDTO(row.getId(), row.getCode(), row.getName(), host, port, useSsl,
                row.getBaseDn(), null, row.getBindDn(), row.getUserFilter(), row.getAttributeMapping(),
                !"DISABLED".equals(row.getSyncMode()), row.getSyncCron(),
                Boolean.TRUE.equals(row.getEnabled()), null, mappingOrNull(row.getAttributeMapping()));
    }

    private static Integer parseIntOrNull(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private SsoConfig requireSso(long id) {
        SsoConfig row = ssoConfigMapper.selectById(id);
        if (row == null || Boolean.TRUE.equals(row.getDeleted())) {
            throw invalid("SSO 配置不存在");
        }
        return row;
    }

    private LdapConfig requireLdap(long id) {
        LdapConfig row = ldapConfigMapper.selectById(id);
        if (row == null || Boolean.TRUE.equals(row.getDeleted())) {
            throw invalid("LDAP 配置不存在");
        }
        return row;
    }

    private void requireUniqueSsoCode(String code, Long id) {
        long count = ssoConfigMapper.selectCount(new LambdaQueryWrapper<SsoConfig>()
                .eq(SsoConfig::getCode, code)
                .ne(id != null, SsoConfig::getId, id)
                .eq(SsoConfig::getDeleted, false));
        if (count > 0) {
            throw invalid("SSO 编码已存在");
        }
    }

    private void requireUniqueLdapCode(String code, Long id) {
        long count = ldapConfigMapper.selectCount(new LambdaQueryWrapper<LdapConfig>()
                .eq(LdapConfig::getCode, code)
                .ne(id != null, LdapConfig::getId, id)
                .eq(LdapConfig::getDeleted, false));
        if (count > 0) {
            throw invalid("LDAP 编码已存在");
        }
    }

    private static String normalizeRequired(String incoming, String existing, String message) {
        String value = incoming != null && !incoming.isBlank() ? incoming : existing;
        if (value == null || value.isBlank()) {
            throw invalid(message);
        }
        return value.trim();
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        if (second != null && !second.isBlank()) {
            return second;
        }
        return null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(IamErrorCode.SSO_CONFIG_INVALID, message);
    }
}

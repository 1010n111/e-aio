package com.eaio.iam.application.saml2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.redis.RedisKit;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.SsoExchangeCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.application.auth.AuthnServiceImpl;
import com.eaio.iam.infrastructure.persistence.entity.SsoConfig;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.mapper.SsoConfigMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import java.io.ByteArrayInputStream;
import java.util.zip.InflaterInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.xml.namespace.QName;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.opensaml.core.config.InitializationService;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.schema.XSAny;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.AttributeStatement;
import org.opensaml.saml.saml2.core.AttributeValue;
import org.opensaml.saml.saml2.core.Audience;
import org.opensaml.saml.saml2.core.AudienceRestriction;
import org.opensaml.saml.saml2.core.Conditions;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.Subject;
import org.opensaml.saml.saml2.core.SubjectConfirmation;
import org.opensaml.saml.saml2.core.SubjectConfirmationData;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.SignatureSigningParameters;
import org.opensaml.xmlsec.keyinfo.impl.X509KeyInfoGeneratorFactory;
import org.opensaml.xmlsec.signature.support.SignatureConstants;
import org.opensaml.xmlsec.signature.support.SignatureSupport;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;

class Saml2SsoServiceTest {

    private static final String IDP_ENTITY = "https://idp.example.test/metadata";
    private static final String SP_ENTITY = "urn:eaio:sp";
    private static final String ACS = "http://localhost:8080/api/saml2/acs";
    private static final String REQUEST_ID = "_req1";
    private static final String NAME_ID = "user@example.test";

    private static KeyPair keyPair;
    private static String certificateBase64;

    private SsoConfigMapper ssoConfigMapper;
    private SysUserMapper sysUserMapper;
    private AuthnServiceImpl authnService;
    private IdGenerator idGenerator;
    private Map<String, String> store;
    private Saml2SsoService service;

    @BeforeAll
    static void initCrypto() throws Exception {
        InitializationService.initialize();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        Instant now = Instant.now();
        X500Name subject = new X500Name("CN=Test IdP");
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(subject,
                BigInteger.valueOf(System.currentTimeMillis()),
                Date.from(now.minus(Duration.ofDays(1))), Date.from(now.plus(Duration.ofDays(30))),
                subject, keyPair.getPublic());
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(
                builder.build(new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate())));
        certificateBase64 = Base64.getEncoder().encodeToString(cert.getEncoded());
    }

    @BeforeEach
    void setUp() {
        ssoConfigMapper = mock(SsoConfigMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        authnService = mock(AuthnServiceImpl.class);
        idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(9001L);
        store = new HashMap<>();
        RedisKit redis = new RedisKit() {
            @Override
            public void set(String key, Object value) {
                store.put(key, JsonUtils.toJson(value));
            }

            @Override
            public void set(String key, Object value, Duration ttl) {
                store.put(key, JsonUtils.toJson(value));
            }

            @Override
            public <T> T get(String key, Class<T> clazz) {
                return null;
            }

            @Override
            public String getAndDelete(String key) {
                return store.remove(key);
            }

            @Override
            public void delete(String key) {
                store.remove(key);
            }

            @Override
            public boolean expire(String key, Duration ttl) {
                return false;
            }

            @Override
            public boolean setIfAbsent(String key, Object value, Duration ttl) {
                return store.putIfAbsent(key, JsonUtils.toJson(value)) == null;
            }

            @Override
            public void push(String queue, Object message) {
            }

            @Override
            public <T> T poll(String queue, Class<T> clazz, Duration timeout) {
                return null;
            }
        };
        Environment environment = mock(Environment.class);
        when(environment.getActiveProfiles()).thenReturn(new String[] {"test"});
        service = new Saml2SsoService(ssoConfigMapper, sysUserMapper, authnService, idGenerator, redis, environment,
                SP_ENTITY, "http://localhost:8080", "/#/login", false);
    }

    @Test
    void metadataAndParseMetadata() {
        String metadata = service.metadata();
        assertThat(metadata).contains(SP_ENTITY, ACS);
        assertThatThrownBy(() -> Saml2SsoService.parseMetadata(null, "c", SP_ENTITY, ACS))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_CONFIG_INVALID.getCode());
    }

    @Test
    void acsValidatesSignedAssertionAndBlocksReplay() throws Exception {
        assertThatThrownBy(() -> service.acs("response", "unknown"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_ASSERTION_INVALID.getCode());

        SsoConfig row = config("{\"nickname\":\"displayName\"}");
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(ssoUser());

        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        String authnId = extractAuthnRequestId(redirect.samlRequest());
        String first = service.acs(signedResponse(authnId, NAME_ID, "_assertion2", "Alice"), redirect.relayState());
        assertThat(first).startsWith("/#/login?ssoCode=");
        String code = first.substring(first.indexOf("ssoCode=") + 8);
        assertThat(store.containsKey("eaio:test:iam:sso:code:" + code)).isTrue();
        assertThat(store.containsKey("eaio:test:iam:saml:assertion:_assertion2")).isTrue();

        Saml2SsoService.AuthnRedirect secondStart = service.start("corp", new MockHttpServletRequest());
        assertThatThrownBy(() -> service.acs(signedResponse(authnId, NAME_ID, "_assertion2", "Alice"),
                secondStart.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_ASSERTION_INVALID.getCode());
    }

    @Test
    void acsRejectsForgedAssertion() throws Exception {
        SsoConfig row = config("{}");
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(ssoUser());
        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        String authnId = extractAuthnRequestId(redirect.samlRequest());
        String valid = new String(Base64.getDecoder().decode(
                signedResponse(authnId, NAME_ID, "_forged", "Alice")), StandardCharsets.UTF_8);
        String forged = Base64.getEncoder().encodeToString(
                valid.replace(">Alice<", ">Mallory<").getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.acs(forged, redirect.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_ASSERTION_INVALID.getCode());
    }

    @Test
    void acsCreatesPendingUserAndForbidsLoginBeforeBinding() throws Exception {
        SsoConfig row = config("{\"nickname\":\"displayName\"}");
        row.setAutoCreateUser(true);
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(null);
        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        String authnId = extractAuthnRequestId(redirect.samlRequest());
        assertThatThrownBy(() -> service.acs(signedResponse(authnId, NAME_ID, "_assertion3", "Alice"),
                redirect.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.IDP_BINDING_REQUIRED.getCode());
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(captor.getValue().getId()).isEqualTo(9001L);
        assertThat(captor.getValue().getSource()).isEqualTo("SSO");
        assertThat(captor.getValue().getExternalId()).isEqualTo(NAME_ID);
        assertThat(captor.getValue().getNickname()).isEqualTo("Alice");
    }

    @Test
    void exchangeSsoCodeIsSingleUseAndIssuesSaml2Tokens() {
        TokenDTO tokens = new TokenDTO("access", "refresh", "Bearer", 3600L, null, false, null);
        when(authnService.issueSsoTokens(any())).thenReturn(tokens);
        store.put("eaio:test:iam:sso:code:once", JsonUtils.toJson(Map.of("nameId", NAME_ID)));
        when(sysUserMapper.selectOne(any())).thenReturn(ssoUser());

        assertThat(service.exchangeSsoCode(new SsoExchangeCmd("once"))).isSameAs(tokens);
        verify(authnService).issueSsoTokens(any());
        assertThatThrownBy(() -> service.exchangeSsoCode(new SsoExchangeCmd("once")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_ASSERTION_INVALID.getCode());
        verify(sysUserMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void acsIgnoresUnknownAttributeTargetsAndRejectsNonStringValues() throws Exception {
        SsoConfig row = config("{\"nickname\":\"displayName\",\"department\":\"dept\"}");
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(ssoUser());
        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        String accepted = service.acs(signedResponse(extractAuthnRequestId(redirect.samlRequest()),
                NAME_ID, "_mapping_ok", "Alice"), redirect.relayState());
        assertThat(accepted).startsWith("/#/login?ssoCode=");

        SsoConfig invalid = config("{\"nickname\":42}");
        when(ssoConfigMapper.selectOne(any())).thenReturn(invalid);
        Saml2SsoService.AuthnRedirect second = service.start("corp", new MockHttpServletRequest());
        assertThatThrownBy(() -> service.acs(signedResponse(extractAuthnRequestId(second.samlRequest()),
                NAME_ID, "_mapping_bad", "Alice"), second.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.IDP_MAPPING_FAILED.getCode());
    }

    @Test
    void parseMetadataRejectsMalformedXmlWithConfigError() {
        assertThatThrownBy(() -> Saml2SsoService.parseMetadata("<not-metadata", "corp", SP_ENTITY, ACS))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.SSO_CONFIG_INVALID.getCode());
    }

    @Test
    void acsMapsDuplicatePendingUserConflictToBindingRequired() throws Exception {
        SsoConfig row = config("{}");
        row.setAutoCreateUser(true);
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(null, ssoUser());
        when(sysUserMapper.insert(any(SysUser.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));
        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        assertThatThrownBy(() -> service.acs(signedResponse(extractAuthnRequestId(redirect.samlRequest()),
                NAME_ID, "_duplicate_pending", "Alice"), redirect.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.IDP_BINDING_REQUIRED.getCode());
    }

    @Test
    void acsMapsAttributeUniqueConflictToMappingFailed() throws Exception {
        SsoConfig row = config("{\"nickname\":\"displayName\"}");
        when(ssoConfigMapper.selectOne(any())).thenReturn(row);
        when(sysUserMapper.selectOne(any())).thenReturn(ssoUser());
        doThrow(new DataIntegrityViolationException("duplicate"))
                .when(sysUserMapper).updateById(any(SysUser.class));
        Saml2SsoService.AuthnRedirect redirect = service.start("corp", new MockHttpServletRequest());
        assertThatThrownBy(() -> service.acs(signedResponse(extractAuthnRequestId(redirect.samlRequest()),
                NAME_ID, "_duplicate_attribute", "Alice"), redirect.relayState()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(IamErrorCode.IDP_MAPPING_FAILED.getCode());
    }

    private SsoConfig config(String mapping) {
        SsoConfig row = new SsoConfig();
        row.setCode("corp");
        row.setProtocol("SAML2");
        row.setEnabled(true);
        row.setEntityId(SP_ENTITY);
        row.setAcsUrl(ACS);
        row.setAttributeMapping(mapping);
        row.setMetadataXml("<md:EntityDescriptor xmlns:md=\"urn:oasis:names:tc:SAML:2.0:metadata\" "
                + "entityID=\"" + IDP_ENTITY + "\">"
                + "<md:IDPSSODescriptor protocolSupportEnumeration=\"urn:oasis:names:tc:SAML:2.0:protocol\">"
                + "<md:KeyDescriptor use=\"signing\"><ds:KeyInfo xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\">"
                + "<ds:X509Data><ds:X509Certificate>" + certificateBase64 + "</ds:X509Certificate></ds:X509Data>"
                + "</ds:KeyInfo></md:KeyDescriptor>"
                + "<md:SingleSignOnService Binding=\"urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect\" "
                + "Location=\"https://idp.example.test/sso\"/>"
                + "</md:IDPSSODescriptor></md:EntityDescriptor>");
        return row;
    }

    private SysUser ssoUser() {
        SysUser user = new SysUser();
        user.setId(42L);
        user.setUsername("sso_corp_1234");
        user.setSource("SSO");
        user.setExternalId(NAME_ID);
        user.setStatus("ACTIVE");
        return user;
    }

    private static String extractAuthnRequestId(String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        String xml;
        String raw = new String(bytes, StandardCharsets.UTF_8);
        if (raw.contains("AuthnRequest")) {
            xml = new String(bytes, StandardCharsets.UTF_8);
        } else {
            try (var in = new InflaterInputStream(new ByteArrayInputStream(bytes), new java.util.zip.Inflater(true))) {
                xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (java.io.IOException ex) {
                throw new IllegalStateException(ex);
            }
        }
        int start = xml.indexOf("ID=\"");
        return xml.substring(start + 4, xml.indexOf('"', start + 4));
    }

    private static XMLObject build(QName name) {
        return XMLObjectProviderRegistrySupport.getBuilderFactory().getBuilder(name).buildObject(name);
    }

    private static XMLObject build(QName name, QName type) {
        return XMLObjectProviderRegistrySupport.getBuilderFactory().getBuilder(type).buildObject(name, type);
    }

    private static String signedResponse(String inResponseTo, String nameId, String assertionId,
                                         String displayName) throws Exception {
        Instant now = Instant.now();
        Response response = (Response) build(Response.DEFAULT_ELEMENT_NAME);
        response.setID("_response" + UUID.randomUUID().toString().replace("-", ""));
        response.setIssueInstant(now);
        response.setDestination(ACS);
        response.setInResponseTo(inResponseTo);
        Issuer issuer = (Issuer) build(Issuer.DEFAULT_ELEMENT_NAME);
        issuer.setValue(IDP_ENTITY);
        response.setIssuer(issuer);
        Status status = (Status) build(Status.DEFAULT_ELEMENT_NAME);
        StatusCode code = (StatusCode) build(StatusCode.DEFAULT_ELEMENT_NAME);
        code.setValue(StatusCode.SUCCESS);
        status.setStatusCode(code);
        response.setStatus(status);

        Assertion assertion = (Assertion) build(Assertion.DEFAULT_ELEMENT_NAME);
        assertion.setID(assertionId);
        assertion.setIssueInstant(now);
        Issuer assertionIssuer = (Issuer) build(Issuer.DEFAULT_ELEMENT_NAME);
        assertionIssuer.setValue(IDP_ENTITY);
        assertion.setIssuer(assertionIssuer);
        Subject subject = (Subject) build(Subject.DEFAULT_ELEMENT_NAME);
        NameID subjectName = (NameID) build(NameID.DEFAULT_ELEMENT_NAME);
        subjectName.setValue(nameId);
        subject.setNameID(subjectName);
        SubjectConfirmation confirmation = (SubjectConfirmation) build(SubjectConfirmation.DEFAULT_ELEMENT_NAME);
        confirmation.setMethod(SubjectConfirmation.METHOD_BEARER);
        SubjectConfirmationData confirmationData = (SubjectConfirmationData)
                build(SubjectConfirmationData.DEFAULT_ELEMENT_NAME);
        confirmationData.setInResponseTo(inResponseTo);
        confirmationData.setRecipient(ACS);
        confirmationData.setNotOnOrAfter(now.plus(Duration.ofMinutes(5)));
        confirmation.setSubjectConfirmationData(confirmationData);
        subject.getSubjectConfirmations().add(confirmation);
        assertion.setSubject(subject);
        Conditions conditions = (Conditions) build(Conditions.DEFAULT_ELEMENT_NAME);
        conditions.setNotBefore(now.minus(Duration.ofMinutes(1)));
        conditions.setNotOnOrAfter(now.plus(Duration.ofMinutes(5)));
        AudienceRestriction restriction = (AudienceRestriction) build(AudienceRestriction.DEFAULT_ELEMENT_NAME);
        Audience audience = (Audience) build(Audience.DEFAULT_ELEMENT_NAME);
        audience.setURI(SP_ENTITY);
        restriction.getAudiences().add(audience);
        conditions.getAudienceRestrictions().add(restriction);
        assertion.setConditions(conditions);
        AttributeStatement statement = (AttributeStatement) build(AttributeStatement.DEFAULT_ELEMENT_NAME);
        Attribute attribute = (Attribute) build(Attribute.DEFAULT_ELEMENT_NAME);
        attribute.setName("displayName");
        AttributeValue value = (AttributeValue) build(AttributeValue.DEFAULT_ELEMENT_NAME);
        ((XSAny) value).setTextContent(displayName);
        attribute.getAttributeValues().add(value);
        statement.getAttributes().add(attribute);
        assertion.getAttributeStatements().add(statement);
        response.getAssertions().add(assertion);

        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(
                new JcaX509v3CertificateBuilder(new X500Name("CN=Test IdP"), BigInteger.ONE,
                        Date.from(now.minus(Duration.ofDays(1))), Date.from(now.plus(Duration.ofDays(30))),
                        new X500Name("CN=Test IdP"), keyPair.getPublic())
                        .build(new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate())));
        SignatureSigningParameters params = new SignatureSigningParameters();
        params.setSigningCredential(new BasicX509Credential(cert, keyPair.getPrivate()));
        params.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
        params.setSignatureReferenceDigestMethod(SignatureConstants.ALGO_ID_DIGEST_SHA256);
        params.setSignatureCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        params.setSignatureReferenceCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        X509KeyInfoGeneratorFactory keyInfoFactory = new X509KeyInfoGeneratorFactory();
        keyInfoFactory.setEmitEntityCertificate(true);
        params.setKeyInfoGenerator(keyInfoFactory.newInstance());
        SignatureSupport.signObject(assertion, params);

        var element = XMLObjectProviderRegistrySupport.getMarshallerFactory().getMarshaller(response).marshall(response);
        String xml = net.shibboleth.shared.xml.SerializeSupport.nodeToString(element);
        return Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
    }
}

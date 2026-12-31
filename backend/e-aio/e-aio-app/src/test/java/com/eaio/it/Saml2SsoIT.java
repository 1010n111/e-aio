package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import javax.xml.namespace.QName;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Saml2SsoIT extends IntegrationTestBase {

    private static final String IDP_ENTITY = "https://idp.example.test/metadata";
    private static final String SP_ENTITY = "urn:eaio:sp";
    private static final String ACS = "http://localhost:8080/api/saml2/acs";
    private static final AtomicLong IDS = new AtomicLong(System.currentTimeMillis() * 1000L);
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).build();

    private static KeyPair keyPair;
    private static String certificateBase64;
    private static String metadataXml;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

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
        metadataXml = "<md:EntityDescriptor xmlns:md=\"urn:oasis:names:tc:SAML:2.0:metadata\" "
                + "entityID=\"" + IDP_ENTITY + "\">"
                + "<md:IDPSSODescriptor protocolSupportEnumeration=\"urn:oasis:names:tc:SAML:2.0:protocol\">"
                + "<md:KeyDescriptor use=\"signing\"><ds:KeyInfo xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\">"
                + "<ds:X509Data><ds:X509Certificate>" + certificateBase64 + "</ds:X509Certificate></ds:X509Data>"
                + "</ds:KeyInfo></md:KeyDescriptor>"
                + "<md:SingleSignOnService Binding=\"urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect\" "
                + "Location=\"https://idp.example.test/sso\"/>"
                + "</md:IDPSSODescriptor></md:EntityDescriptor>";
    }

    @Test
    void metadataFullLoginAndReplayProtection() throws Exception {
        long configId = insertConfig(false, "{\"nickname\":\"displayName\"}");
        String code = "it-" + configId;
        String nameId = "active-" + configId + "@example.test";
        long userId = IDS.incrementAndGet();
        insertUser(userId, nameId);

        HttpResponse<String> metadata = get("/api/saml2/metadata");
        assertThat(metadata.statusCode()).isEqualTo(200);
        assertThat(metadata.body()).contains(SP_ENTITY, ACS);

        Start first = start(code);
        String assertionId = "_assert_" + configId;
        HttpResponse<String> acs = postAcs(signedResponse(first.authnId(), nameId, assertionId, "Alice"),
                first.relayState());
        assertThat(acs.statusCode()).isEqualTo(302);
        String loginLocation = acs.headers().firstValue("Location").orElseThrow();
        assertThat(loginLocation).contains("ssoCode=");
        assertThat(acs.body()).doesNotContain("\"code\"");
        String ssoCode = queryParam(loginLocation, "ssoCode");
        assertThat(ssoCode).isNotBlank();

        HttpResponse<String> exchange = postJson("/api/iam/auth/SsoExchange",
                "{\"ssoCode\":\"" + ssoCode + "\"}");
        assertThat(exchange.statusCode()).isEqualTo(200);
        assertThat(exchange.body()).contains("\"code\":0", "\"accessToken\"", "\"tokenType\":\"Bearer\"");

        Start second = start(code);
        HttpResponse<String> replay = postAcs(signedResponse(second.authnId(), nameId, assertionId, "Alice"),
                second.relayState());
        assertThat(replay.statusCode()).isEqualTo(302);
        assertThat(replay.headers().firstValue("Location").orElseThrow()).contains("ssoError=21052");
        assertThat(replay.body()).doesNotContain("\"code\"");

        HttpResponse<String> reused = postJson("/api/iam/auth/SsoExchange",
                "{\"ssoCode\":\"" + ssoCode + "\"}");
        assertThat(reused.statusCode()).isEqualTo(200);
        assertThat(reused.body()).contains("\"code\":21052").doesNotContain("\"accessToken\"");
    }

    @Test
    void samlFailuresRedirectWithoutResultOrIdempotency() throws Exception {
        HttpResponse<String> missingResponse = postForm("/api/saml2/acs", "SAMLResponse=&RelayState=");
        assertThat(missingResponse.statusCode()).isEqualTo(302);
        assertThat(missingResponse.headers().firstValue("Location").orElseThrow()).contains("ssoError=21052");
        assertThat(missingResponse.body()).doesNotContain("\"code\"");

        HttpResponse<String> missingConfig = get("/api/saml2/sso");
        assertThat(missingConfig.statusCode()).isEqualTo(302);
        assertThat(missingConfig.headers().firstValue("Location").orElseThrow()).contains("ssoError=21050");
        assertThat(missingConfig.body()).doesNotContain("\"code\"");

        long configId = insertConfig(false, "{\"nickname\":\"displayName\"}");
        String code = "it-" + configId;
        String nameId = "forged-" + configId + "@example.test";
        insertUser(IDS.incrementAndGet(), nameId);
        Start start = start(code);
        String valid = new String(Base64.getDecoder().decode(
                signedResponse(start.authnId(), nameId, "_forged_" + configId, "Alice")), StandardCharsets.UTF_8);
        String forged = Base64.getEncoder().encodeToString(
                valid.replace(">Alice<", ">Mallory<").getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> tampered = postAcs(forged, start.relayState());
        assertThat(tampered.statusCode()).isEqualTo(302);
        assertThat(tampered.headers().firstValue("Location").orElseThrow()).contains("ssoError=21052");
        assertThat(tampered.body()).doesNotContain("\"code\"");
    }

    @Test
    void autoCreateCreatesOnePendingUserAndForbidsLogin() throws Exception {
        long configId = insertConfig(true, "{\"nickname\":\"displayName\"}");
        String code = "it-" + configId;
        String nameId = "pending-" + configId + "@example.test";

        Start first = start(code);
        HttpResponse<String> acs = postAcs(signedResponse(first.authnId(), nameId, "_pending_" + configId, "Alice"),
                first.relayState());
        assertThat(acs.statusCode()).isEqualTo(302);
        assertThat(acs.headers().firstValue("Location").orElseThrow()).contains("ssoError=21054");
        assertThat(userCount(nameId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select status from eaio_iam.sys_user where source = 'SSO' and external_id = ?",
                String.class, nameId)).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
                "select user_type from eaio_iam.sys_user where source = 'SSO' and external_id = ?",
                String.class, nameId)).isEqualTo("PERSON");

        Start second = start(code);
        HttpResponse<String> again = postAcs(signedResponse(second.authnId(), nameId, "_pending2_" + configId, "Alice"),
                second.relayState());
        assertThat(again.statusCode()).isEqualTo(302);
        assertThat(again.headers().firstValue("Location").orElseThrow()).contains("ssoError=21054");
        assertThat(userCount(nameId)).isEqualTo(1);
    }

    private long insertConfig(boolean autoCreate, String mapping) {
        long id = IDS.incrementAndGet();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("insert into eaio_iam.sso_config "
                        + "(id, code, name, protocol, metadata_xml, entity_id, acs_url, attribute_mapping, "
                        + "auto_create_user, enabled, created_at, updated_at, version, deleted) "
                        + "values (?, ?, ?, 'SAML2', ?, ?, ?, ?, ?, true, ?, ?, 0, false)",
                id, "it-" + id, "IT SAML", metadataXml, SP_ENTITY, ACS, mapping, autoCreate, now, now);
        return id;
    }

    private void insertUser(long id, String nameId) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("insert into eaio_iam.sys_user "
                        + "(id, username, nickname, user_type, status, source, external_id, "
                        + "created_at, updated_at, version, deleted) "
                        + "values (?, ?, ?, 'PERSON', 'ACTIVE', 'SSO', ?, ?, ?, 0, false)",
                id, "sso_it_" + id, "IT User", nameId, now, now);
    }

    private long userCount(String nameId) {
        Long count = jdbc.queryForObject(
                "select count(*) from eaio_iam.sys_user where source = 'SSO' and external_id = ?",
                Long.class, nameId);
        return count == null ? 0 : count;
    }

    private Start start(String code) throws Exception {
        HttpResponse<String> response = get("/api/saml2/sso?configCode=" + enc(code));
        assertThat(response.statusCode()).isEqualTo(302);
        String location = response.headers().firstValue("Location").orElseThrow();
        assertThat(location).startsWith("https://idp.example.test/sso?");
        String samlRequest = queryParam(location, "SAMLRequest");
        String relayState = queryParam(location, "RelayState");
        assertThat(samlRequest).isNotBlank();
        assertThat(relayState).isNotBlank();
        return new Start(extractAuthnRequestId(samlRequest), relayState);
    }

    private HttpResponse<String> postAcs(String samlResponse, String relayState) throws Exception {
        return postForm("/api/saml2/acs",
                "SAMLResponse=" + enc(samlResponse) + "&RelayState=" + enc(relayState));
    }

    private HttpResponse<String> get(String path) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postForm(String path, String body) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postJson(String path, String body) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String queryParam(String location, String name) {
        int question = location.indexOf('?');
        if (question < 0) {
            return null;
        }
        for (String pair : location.substring(question + 1).split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0 && pair.substring(0, equals).equals(name)) {
                return URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String extractAuthnRequestId(String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        String raw = new String(bytes, StandardCharsets.UTF_8);
        String xml = raw;
        if (!raw.contains("AuthnRequest")) {
            try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(bytes), new Inflater(true))) {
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

    private record Start(String authnId, String relayState) {
    }
}

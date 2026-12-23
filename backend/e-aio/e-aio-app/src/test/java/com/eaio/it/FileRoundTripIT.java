package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.port.OrgContextPort;
import com.eaio.platform.infrastructure.storage.FilePresignTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FileRoundTripIT extends IntegrationTestBase {





    static {
        System.setProperty(FilePresignTokenService.SECRET_ENV, "it-file-presign-secret-0123456789abcdef");
        System.setProperty("eaio.file.local-root", "target/it-files");
    }

    @TestConfiguration
    static class OrgContextStub {

        static final AtomicReference<OrgContextPort.OrgContext> CURRENT = new AtomicReference<>();

        @Bean
        @Primary
        OrgContextPort orgContextPort() {
            return () -> Optional.ofNullable(CURRENT.get());
        }
    }

    private static final long IT_ORG_ID = 9100L;
    private static final long IT_USER_ID = 9101L;

    private static final String IT_PRESIGN_SECRET = "it-file-presign-secret-0123456789abcdef";

    @Autowired
    private FileApi fileApi;

    @Autowired
    private DataSource dataSource;

    @LocalServerPort
    private int port;

    @BeforeEach
    void signIn() {
        OrgContextStub.CURRENT.set(new OrgContextPort.OrgContext(IT_ORG_ID, IT_USER_ID));
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource);
    }

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    @Test
    @DisplayName("上传→下载→删除：字节与 sha256 一致、下载响应头齐备、删除后 20014 且行被软删")
    void uploadDownloadDeleteRoundTrip() throws Exception {
        byte[] content = ("文件中心往返 " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
        FileDTO uploaded = upload(content, "round-trip.txt", "text/plain");
        assertThat(uploaded.sha256()).isEqualTo(sha256(content));
        assertThat(uploaded.sizeBytes()).isEqualTo(content.length);

        ResponseEntity<byte[]> downloaded = client().post().uri("/api/platform/file/Download")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"fileId\":" + uploaded.id() + "}")
                .retrieve().toEntity(byte[].class);

        assertThat(downloaded.getBody()).isEqualTo(content);
        String disposition = downloaded.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(disposition).as("RFC 5987 的 filename* 是中文文件名的唯一无损载体")
                .startsWith("attachment; ").contains("filename*=UTF-8''round-trip.txt");
        assertThat(downloaded.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(downloaded.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("private, no-store");
        assertThat(downloaded.getHeaders().getContentType()).as("绝不能是 JSON，否则前端会当错误响应")
                .isNotEqualTo(MediaType.APPLICATION_JSON);

        Map<String, Object> row = jdbc().queryForMap(
                "select storage_path, deleted, sha256 from eaio_platform.file where id = ?", uploaded.id());
        assertThat((Boolean) row.get("deleted")).isFalse();
        assertThat(row.get("sha256")).isEqualTo(sha256(content));
        assertThat(readOutsideRootEvidence(String.valueOf(row.get("storage_path"))))
                .as("列表返回体里不得出现物理路径").isFalse();

        long deleteAuditsAfterUpload = auditCount(uploaded.id(), "DELETE");

        String deleted = post("/api/platform/file/Del",
                "{\"fileId\":" + uploaded.id() + ",\"version\":" + uploaded.version() + "}");
        assertThat(deleted).as("删除本身要成功（不是版本冲突/权限拒绝/鉴权缺失）").contains("\"code\":0");
        assertThat(jdbc().queryForObject("select deleted from eaio_platform.file where id = ?", Boolean.class,
                uploaded.id())).as("软删标记已落库（响应：" + deleted + "）").isTrue();
        assertThat(post("/api/platform/file/GetMeta", "{\"fileId\":" + uploaded.id() + "}"))
                .as("删除后元数据 → 20014").contains("\"code\":20014");
        assertThat(downloadBody(uploaded.id())).as("删除后下载 → 20014").contains("\"code\":20014");
        assertThat(auditCount(uploaded.id(), "DELETE")).as("删除必须写入审计事件")
                .isGreaterThan(deleteAuditsAfterUpload);
    }

    @Test
    @DisplayName("预签名：签发可下载、伪造/篡改/过期一律 20016（先比签名再判时效）")
    void presignSignatureValidation() {
        byte[] content = "presign".getBytes(StandardCharsets.UTF_8);
        FileDTO uploaded = upload(content, "presign.txt", "text/plain");

        String urlResponse = post("/api/platform/file/GetUrl",
                "{\"fileId\":" + uploaded.id() + ",\"expireSeconds\":600}");
        assertThat(urlResponse).contains("\"code\":0");
        @SuppressWarnings("unchecked")
        Map<String, Object> urlData = (Map<String, Object>) data(urlResponse);
        String url = String.valueOf(urlData.get("url"));
        assertThat(url).startsWith("/api/platform/file/Download?fileId=").contains("&exp=").contains("&sig=");

        assertThat(getBytes("http://localhost:" + port + url)).as("有效签名可下载").isEqualTo(content);

        char last = url.charAt(url.length() - 1);
        String tampered = url.substring(0, url.length() - 1) + (last == '0' ? '1' : '0');
        assertThat(getBody("http://localhost:" + port + tampered)).contains("\"code\":20016");

        assertThat(getBody("http://localhost:" + port
                + url.replace("fileId=" + uploaded.id(), "fileId=" + (uploaded.id() + 1))))
                .contains("\"code\":20016");

        assertThat(getBody("http://localhost:" + port + expiredUrl(uploaded.id(), 300)))
                .as("签名对但已过期 → 20016").contains("\"code\":20016");

        assertThat(getBody("http://localhost:" + port + "/api/platform/file/Download?fileId=" + uploaded.id()))
                .as("没有 exp/sig 的裸链接 → 20016").contains("\"code\":20016");
    }

    @Test
    @DisplayName("可见性 fail-closed：上传者本人可下载；其他人（异组织、无 platform:file:download）→ 20017 且被留痕")
    void visibilityAllowsUploaderOnly() {
        byte[] content = "private".getBytes(StandardCharsets.UTF_8);
        FileDTO uploaded = upload(content, "private.txt", "text/plain");
        assertThat(uploaded.uploaderId()).as("上传者来自当前组织上下文").isEqualTo(IT_USER_ID);
        assertThat(downloadBody(uploaded.id())).as("本人可下载（不是 20014/20017）")
                .doesNotContain("20014").doesNotContain("20017");
        assertThat(getBody("http://localhost:" + port + signedUrl(uploaded.id())))
                .as("本人：预签名链接同样可下载").isEqualTo(new String(content, StandardCharsets.UTF_8));

        String presignedUrl = signedUrl(uploaded.id());
        long deniedAuditsBefore = auditCount(uploaded.id(), "DOWNLOAD_DENIED");
        OrgContextStub.CURRENT.set(new OrgContextPort.OrgContext(IT_ORG_ID + 1, IT_USER_ID + 1));

        ItSecurityConfig.setLimitedAuthorities(java.util.List.of("platform:file:get"));
        String denied;
        String deniedMeta;
        try {
            denied = getBody("http://localhost:" + port + presignedUrl);
            deniedMeta = post("/api/platform/file/GetMeta", "{\"fileId\":" + uploaded.id() + "}");
        } finally {
            ItSecurityConfig.setLimitedAuthorities(null);
        }
        assertThat(denied).as("不可见时必须是文件级 20017（携带文件上下文），不是通用 10403")
                .contains("\"code\":20017").doesNotContain("10403");
        assertThat(auditCount(uploaded.id(), "DOWNLOAD_DENIED")).as("拒绝下载必须写入审计事件")
                .isGreaterThan(deniedAuditsBefore);
        assertThat(deniedMeta)
                .as("元数据接口同样收敛（5.2 给 GetMeta 列了 20017）").contains("\"code\":20017");
    }

    @Test
    @DisplayName("校验与幂等：白名单外 20012、列表接口不需要幂等键、写动作缺键 10001、Del 版本过期 10003")
    void validationAndIdempotencyRules() {
        String rejected = uploadExpectingBody("virus.exe", "application/octet-stream",
                "MZ".getBytes(StandardCharsets.UTF_8));
        assertThat(rejected).contains("\"code\":20012");

        FileDTO uploaded = upload("idem".getBytes(StandardCharsets.UTF_8), "idem.txt", "text/plain");

        assertThat(post("/api/platform/file/GetPage", "{\"pageNum\":1,\"pageSize\":10}"))
                .as("列表是读动作：不带幂等键也正常").contains("\"code\":0");
        assertThat(post("/api/platform/file/Del", "{\"fileId\":" + uploaded.id() + ",\"version\":0}",
                false))
                .as("Del 是写动作：缺 Idempotency-Key → 10001").contains("\"code\":10001");
        assertThat(post("/api/platform/file/Del",
                "{\"fileId\":" + uploaded.id() + ",\"version\":" + (uploaded.version() + 99) + "}"))
                .as("版本过期 → 10003").contains("\"code\":10003");
    }

    @Test
    @DisplayName("绑定与分页：重复绑定幂等；按 bizType+bizId 过滤只回绑定过的文件；列表不含物理路径")
    void bindAndFilterByBiz() {
        FileDTO first = upload("a".getBytes(StandardCharsets.UTF_8), "bound-a.txt", "text/plain");
        long bizId = 770000L + System.nanoTime() % 1000L;
        String bindBody = "{\"bizType\":\"it.file.case\",\"bizId\":" + bizId + ",\"fileIds\":["
                + first.id() + "]}";

        assertThat(post("/api/platform/file/Bind", bindBody)).contains("\"code\":0");
        assertThat(post("/api/platform/file/Bind", bindBody)).as("重复绑定不报错（5.4 的幂等约定）")
                .contains("\"code\":0");
        assertThat(jdbc().queryForObject("select count(*) from eaio_platform.file_binding"
                + " where file_id = ? and biz_type = 'it.file.case'", Integer.class, first.id()))
                .as("幂等的落点是唯一键，不是应用层去重").isEqualTo(1);

        String page = post("/api/platform/file/GetPage",
                "{\"bizType\":\"it.file.case\",\"bizId\":" + bizId + ",\"pageNum\":1,\"pageSize\":10}");
        assertThat(page).contains("\"code\":0").contains("bound-a.txt");
        assertThat(page).as("列表绝不外泄物理路径").doesNotContain("storage_path").doesNotContain("/01/");
    }


    private FileDTO upload(byte[] content, String fileName, String contentType) {
        String body = uploadExpectingBody(fileName, contentType, content);
        assertThat(body).contains("\"code\":0");
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) data(body);
        return fileApi.getMeta(((Number) data.get("id")).longValue());
    }

    @SuppressWarnings("unchecked")
    private String uploadExpectingBody(String fileName, String contentType, byte[] content) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        return client().post().uri("/api/platform/file/Upload")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve().body(String.class);
    }

    private String post(String path, String json) {
        return post(path, json, true);
    }

    private String post(String path, String json, boolean idempotent) {
        RestClient.RequestBodySpec spec = client().post().uri(path).contentType(MediaType.APPLICATION_JSON);
        if (idempotent) {
            spec = spec.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        return spec.body(json).retrieve().body(String.class);
    }

    private String downloadBody(long fileId) {
        return post("/api/platform/file/Download", "{\"fileId\":" + fileId + "}");
    }

    @SuppressWarnings("unchecked")
    private String signedUrl(long fileId) {
        String response = post("/api/platform/file/GetUrl", "{\"fileId\":" + fileId + ",\"expireSeconds\":600}");
        assertThat(response).contains("\"code\":0");
        return String.valueOf(((Map<String, Object>) data(response)).get("url"));
    }

    private byte[] getBytes(String url) {
        return client().get().uri(URI.create(url)).retrieve().body(byte[].class);
    }

    private String getBody(String url) {
        return client().get().uri(URI.create(url)).retrieve().body(String.class);
    }

    private String expiredUrl(long fileId, long secondsAgo) {
        long exp = Instant.now().getEpochSecond() - secondsAgo;
        return "/api/platform/file/Download?fileId=" + fileId + "&exp=" + exp + "&sig=" + hmac(fileId, exp);
    }

    private static String hmac(long fileId, long exp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(IT_PRESIGN_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((fileId + "|" + exp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] sha(byte[] content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(byte[] content) {
        return HexFormat.of().formatHex(sha(content));
    }

    private boolean readOutsideRootEvidence(String storagePath) {
        String page = post("/api/platform/file/GetPage", "{\"pageNum\":1,\"pageSize\":200}");
        return page.contains("storage_path") || page.contains("\"" + storagePath + "\"");
    }

    private long auditCount(long fileId, String action) {
        return jdbc().queryForObject(
                "select count(*) from eaio_audit.audit_event where module = 'platform'"
                        + " and object_id = ? and after_value->>'action' = ?",
                Long.class, String.valueOf(fileId), action);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(String response) {
        Map<String, Object> envelope = JsonUtils.fromJson(response, Map.class);
        return (Map<String, Object>) envelope.get("data");
    }
}

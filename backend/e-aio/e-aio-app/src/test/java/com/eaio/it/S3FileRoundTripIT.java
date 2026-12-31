package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.port.OrgContextPort;
import com.eaio.platform.infrastructure.storage.FilePresignTokenService;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import org.junit.jupiter.api.BeforeAll;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eaio.file.storage-type=S3"})
@ActiveProfiles({"it", "s3"})
class S3FileRoundTripIT extends IntegrationTestBase {

    private static final String BUCKET = "eaio-it-files";
    private static final String ACCESS_KEY = "it-access-key";
    private static final String SECRET_KEY = "it-secret-key-0123456789";

    @SuppressWarnings("resource")
    private static final GenericContainer<?> MINIO =
            new GenericContainer<>(DockerImageName.parse("coollabsio/minio:RELEASE.2025-10-15T17-29-55Z"))
                    .withCommand("server /data")
                    .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
                    .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
                    .withExposedPorts(9000)
                    .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    static {
        System.setProperty(FilePresignTokenService.SECRET_ENV, "it-file-presign-secret-0123456789abcdef");
        System.setProperty("eaio.file.local-root", "target/it-s3-files");
        if (DockerClientFactory.instance().isDockerAvailable()) {
            MINIO.start();
        }
    }

    @DynamicPropertySource
    static void minioProperties(DynamicPropertyRegistry registry) {
        registry.add("eaio.file.s3.endpoint", () -> "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000));
        registry.add("eaio.file.s3.bucket", () -> BUCKET);
        registry.add("eaio.file.s3.access-key", () -> ACCESS_KEY);
        registry.add("eaio.file.s3.secret-key", () -> SECRET_KEY);
    }

    @BeforeAll
    static void createBucket() throws Exception {
        if (!DockerClientFactory.instance().isDockerAvailable()) {
            return;
        }
        minioClient().makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
    }

    private static MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint("http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000))
                .credentials(ACCESS_KEY, SECRET_KEY)
                .build();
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

    private static final long IT_ORG_ID = 9200L;
    private static final long IT_USER_ID = 9201L;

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
    @DisplayName("S3 上传→下载→预签名直取→删除：DB storage_type=S3、MinIO 对象与字节一致")
    void s3UploadDownloadPresignDeleteRoundTrip() throws Exception {
        byte[] content = ("S3 文件中心往返 " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
        FileDTO uploaded = upload(content, "s3-round-trip.txt", "text/plain");
        assertThat(uploaded.sha256()).isEqualTo(sha256(content));
        assertThat(uploaded.sizeBytes()).isEqualTo(content.length);

        Map<String, Object> row = jdbc().queryForMap(
                "select storage_type, storage_path, deleted, sha256 from eaio_platform.file where id = ?",
                uploaded.id());
        assertThat(row.get("storage_type")).isEqualTo("S3");
        assertThat((Boolean) row.get("deleted")).isFalse();
        assertThat(row.get("sha256")).isEqualTo(sha256(content));
        String storagePath = String.valueOf(row.get("storage_path"));
        assertThat(storagePath).matches("files/\\d{4}/\\d{2}/\\d{2}/" + uploaded.id() + "\\.txt");
        assertThat(minioClient().statObject(StatObjectArgs.builder().bucket(BUCKET).object(storagePath).build())
                .size()).isEqualTo(content.length);

        ResponseEntity<byte[]> downloaded = client().post().uri("/api/platform/file/Download")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"fileId\":" + uploaded.id() + "}")
                .retrieve().toEntity(byte[].class);
        assertThat(downloaded.getBody()).isEqualTo(content);
        assertThat(downloaded.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment; ").contains("filename*=UTF-8''s3-round-trip.txt");
        assertThat(downloaded.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(downloaded.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("private, no-store");
        assertThat(downloaded.getHeaders().getContentType()).isNotEqualTo(MediaType.APPLICATION_JSON);

        String urlResponse = post("/api/platform/file/GetUrl",
                "{\"fileId\":" + uploaded.id() + ",\"expireSeconds\":600}");
        assertThat(urlResponse).contains("\"code\":0");
        @SuppressWarnings("unchecked")
        Map<String, Object> urlData = (Map<String, Object>) data(urlResponse);
        String url = String.valueOf(urlData.get("url"));
        assertThat(url).contains("/" + BUCKET + "/" + storagePath).contains("X-Amz-Signature=");
        assertThat(RestClient.create().get().uri(URI.create(url)).retrieve().toEntity(byte[].class).getBody())
                .as("MinIO 预签名 URL 直接 HTTP GET 可取回原字节").isEqualTo(content);

        String deleted = post("/api/platform/file/Del",
                "{\"fileId\":" + uploaded.id() + ",\"version\":" + uploaded.version() + "}");
        assertThat(deleted).contains("\"code\":0");
        assertThat(jdbc().queryForObject("select deleted from eaio_platform.file where id = ?", Boolean.class,
                uploaded.id())).isTrue();
        assertThat(post("/api/platform/file/GetMeta", "{\"fileId\":" + uploaded.id() + "}"))
                .contains("\"code\":20014");
        assertThat(post("/api/platform/file/Download", "{\"fileId\":" + uploaded.id() + "}"))
                .contains("\"code\":20014");
    }

    private FileDTO upload(byte[] content, String fileName, String contentType) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        String body = client().post().uri("/api/platform/file/Upload")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(form)
                .retrieve().body(String.class);
        assertThat(body).contains("\"code\":0");
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) data(body);
        return fileApi.getMeta(((Number) data.get("id")).longValue());
    }

    private String post(String path, String json) {
        return client().post().uri(path).contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(json).retrieve().body(String.class);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(String response) {
        Map<String, Object> envelope = JsonUtils.fromJson(response, Map.class);
        return (Map<String, Object>) envelope.get("data");
    }
}

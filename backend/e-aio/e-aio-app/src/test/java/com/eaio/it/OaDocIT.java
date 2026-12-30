package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.OaIdCmd;
import com.eaio.oa.doc.DocService;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OaDocIT extends IntegrationTestBase {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TestConfiguration
    static class FileApiStub {

        @Bean
        @Primary
        FileApi fileApi() {
            AtomicLong sequence = new AtomicLong(500000L);
            return (FileApi) Proxy.newProxyInstance(FileApi.class.getClassLoader(),
                    new Class<?>[] {FileApi.class}, (proxy, method, args) -> {
                        if ("upload".equals(method.getName())) {
                            FileUploadCmd cmd = (FileUploadCmd) args[0];
                            long fileId = sequence.incrementAndGet();
                            return new FileDTO(fileId, cmd.fileName(), "txt", cmd.contentType(),
                                    cmd.size() == null ? 0L : cmd.size(), "sha256-it-" + fileId, "LOCAL",
                                    1L, 1L, "IT", Instant.now(), 1, "http://it-files/" + fileId);
                        }
                        if ("getUrl".equals(method.getName())) {
                            long fileId = (Long) args[0];
                            int expireSeconds = (Integer) args[1];
                            return new FileUrlDTO(fileId,
                                    "http://it-files/" + fileId + "?exp=" + expireSeconds,
                                    Instant.now().plusSeconds(expireSeconds), "LOCAL");
                        }
                        if ("bind".equals(method.getName())) {
                            return null;
                        }
                        Class<?> returnType = method.getReturnType();
                        if (returnType == boolean.class) {
                            return false;
                        }
                        if (returnType == int.class) {
                            return 0;
                        }
                        if (returnType == long.class) {
                            return 0L;
                        }
                        return null;
                    });
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DocService docService;

    @Test
    void uploadVersionRestoreGrantDownloadAndOutbox() throws Exception {
        String unique = UUID.randomUUID().toString();
        String docName = "IT文档-" + unique + ".txt";

        JsonNode created = createDoc(docName, "摘要", "PRIVATE", "a,b", "hello".getBytes(StandardCharsets.UTF_8),
                "a.txt");
        assertThat(created.path("code").asInt()).isZero();
        long docId = created.path("data").path("id").asLong();
        assertThat(created.path("data").path("currentVersionNo").asInt()).isOne();

        JsonNode page = postJson("/api/oa/doc/GetPage",
                "{\"keyword\":\"IT文档-" + unique + "\",\"pageNum\":1,\"pageSize\":10}");
        assertThat(page.path("code").asInt()).isZero();
        assertThat(page.path("data").path("records").size()).isGreaterThanOrEqualTo(1);

        JsonNode detail = postJson("/api/oa/doc/Get", "{\"id\":" + docId + "}");
        assertThat(detail.path("code").asInt()).isZero();
        assertThat(detail.path("data").path("name").asText()).isEqualTo(docName);

        JsonNode uploaded = uploadVersion(docId, "second", "v2.txt", "second".getBytes(StandardCharsets.UTF_8));
        assertThat(uploaded.path("code").asInt()).isZero();
        assertThat(uploaded.path("data").path("currentVersionNo").asInt()).isEqualTo(2);

        JsonNode versions = postJson("/api/oa/doc/GetVersions", "{\"id\":" + docId + "}");
        assertThat(versions.path("code").asInt()).isZero();
        assertThat(versions.path("data").size()).isEqualTo(2);
        long v1Id = versions.path("data").get(1).path("id").asLong();
        assertThat(versions.path("data").get(0).path("versionNo").asInt()).isEqualTo(2);
        assertThat(versions.path("data").get(0).path("uploaderName").asText()).isNotBlank();

        JsonNode restored = postJson("/api/oa/doc/RestoreVersion",
                "{\"docId\":" + docId + ",\"versionId\":" + v1Id + "}");
        assertThat(restored.path("code").asInt()).isZero();
        assertThat(restored.path("data").path("currentVersionNo").asInt()).isEqualTo(3);
        assertThat(restored.path("data").path("fileId").asLong())
                .isEqualTo(versions.path("data").get(1).path("fileId").asLong());

        JsonNode afterRestore = postJson("/api/oa/doc/GetVersions", "{\"id\":" + docId + "}");
        assertThat(afterRestore.path("data").size()).isEqualTo(3);
        assertThat(afterRestore.path("data").get(0).path("comment").asText()).isEqualTo("恢复自 v1");

        JsonNode grant = postJson("/api/oa/doc/Grant",
                "{\"docId\":" + docId + ",\"subjectType\":\"USER\",\"subjectId\":999999,"
                        + "\"permission\":\"READ\"}");
        assertThat(grant.path("code").asInt()).isZero();
        JsonNode permissions = postJson("/api/oa/doc/GetPermissions", "{\"id\":" + docId + "}");
        assertThat(permissions.path("code").asInt()).isZero();
        assertThat(permissions.path("data").size()).isGreaterThanOrEqualTo(1);

        JsonNode download = postJson("/api/oa/doc/Download", "{\"id\":" + docId + "}");
        assertThat(download.path("code").asInt()).isZero();
        assertThat(download.path("data").asText()).startsWith("http://it-files/");

        Integer outboxCount = jdbc.queryForObject(
                "SELECT count(*) FROM eaio_oa.event_outbox WHERE aggregate_id = ? AND event_type = 'DocUploadedEvent'",
                Integer.class, docId);
        assertThat(outboxCount).isGreaterThanOrEqualTo(3);

        JsonNode duplicate = createDoc(docName, "x", "PRIVATE", null, "x".getBytes(StandardCharsets.UTF_8),
                "a.txt");
        assertThat(duplicate.path("code").asInt()).isEqualTo(26042);

        JsonNode badExt = createDoc("bad-" + unique + ".exe", "x", "PRIVATE", null,
                "x".getBytes(StandardCharsets.UTF_8), "evil.exe");
        assertThat(badExt.path("code").asInt()).isEqualTo(26047);

        TenantContext intruder = new TenantContext(888888L, "intruder", 999L, "/", false, "it", 0);
        TenantContextHolder.set(intruder);
        try {
            assertThatThrownBy(() -> docService.get(new OaIdCmd(docId)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("code").isEqualTo(OaErrorCode.DOC_ACCESS_DENIED.getCode());
        } finally {
            TenantContextHolder.clear();
        }
    }

    private JsonNode createDoc(String name, String summary, String visibility, String tags, byte[] content,
            String filename) throws IOException {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("name", name);
        if (summary != null) {
            form.add("summary", summary);
        }
        form.add("visibility", visibility);
        if (tags != null) {
            form.add("tags", tags);
        }
        form.add("file", fileResource(content, filename));
        return postMultipart("/api/oa/doc/Create", form);
    }

    private JsonNode uploadVersion(long docId, String comment, String filename, byte[] content) throws IOException {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("id", String.valueOf(docId));
        form.add("comment", comment);
        form.add("file", fileResource(content, filename));
        return postMultipart("/api/oa/doc/UploadVersion", form);
    }

    private static ByteArrayResource fileResource(byte[] content, String filename) {
        return new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private JsonNode postJson(String path, String body) throws IOException {
        String response = RestClient.create("http://localhost:" + port).post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(body).retrieve().body(String.class);
        return MAPPER.readTree(response);
    }

    private JsonNode postMultipart(String path, MultiValueMap<String, Object> form) throws IOException {
        String response = RestClient.create("http://localhost:" + port).post().uri(path)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(form).retrieve().body(String.class);
        return MAPPER.readTree(response);
    }
}

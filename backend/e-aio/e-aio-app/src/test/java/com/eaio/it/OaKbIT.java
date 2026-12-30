package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OaKbIT extends IntegrationTestBase {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void resetAuthorities() {
        ItSecurityConfig.setLimitedAuthorities(null);
    }

    @Test
    @DisplayName("知识库/分类树/文章状态机/检索/可见性与权限过滤全链路")
    void kbFullFlow() throws IOException {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        JsonNode kb = postJson("/api/oa/kb/Save",
                "{\"name\":\"IT知识库-" + suffix + "\",\"description\":\"集成测试\",\"visibility\":\"ORG\"}", true);
        assertThat(kb.path("code").asInt()).isZero();
        long kbId = kb.path("data").path("id").asLong();

        JsonNode page = postJson("/api/oa/kb/GetPage",
                "{\"keyword\":\"IT知识库-" + suffix + "\",\"pageNum\":1,\"pageSize\":10}", false);
        assertThat(page.path("code").asInt()).isZero();
        assertThat(page.path("data").path("records").toString()).contains(String.valueOf(kbId));

        JsonNode rootCat = postJson("/api/oa/kbCategory/Save",
                "{\"kbId\":" + kbId + ",\"name\":\"根分类-" + suffix + "\",\"sortOrder\":1}", true);
        assertThat(rootCat.path("code").asInt()).isZero();
        long rootCatId = rootCat.path("data").path("id").asLong();
        JsonNode childCat = postJson("/api/oa/kbCategory/Save",
                "{\"kbId\":" + kbId + ",\"parentId\":" + rootCatId + ",\"name\":\"子分类-" + suffix + "\"}", true);
        assertThat(childCat.path("code").asInt()).isZero();
        long childCatId = childCat.path("data").path("id").asLong();
        assertThat(childCat.path("data").path("path").asText()).isEqualTo("/" + rootCatId + "/" + childCatId);

        JsonNode tree = postJson("/api/oa/kbCategory/GetTree", "{\"kbId\":" + kbId + "}", false);
        assertThat(tree.path("code").asInt()).isZero();
        JsonNode rootNode = findById(tree.path("data"), rootCatId);
        assertThat(rootNode).isNotNull();
        assertThat(rootNode.path("children").size()).isEqualTo(1);
        assertThat(rootNode.path("children").get(0).path("id").asLong()).isEqualTo(childCatId);

        JsonNode duplicate = postJson("/api/oa/kbCategory/Save",
                "{\"kbId\":" + kbId + ",\"name\":\"根分类-" + suffix + "\"}", true);
        assertThat(duplicate.path("code").asInt()).isEqualTo(26059);

        JsonNode deleteWithChild = postJson("/api/oa/kbCategory/Delete",
                "{\"id\":" + rootCatId + "}", true);
        assertThat(deleteWithChild.path("code").asInt()).isEqualTo(26053);

        JsonNode article = postJson("/api/oa/kbArticle/Save",
                "{\"kbId\":" + kbId + ",\"categoryId\":" + childCatId + ",\"title\":\"文章-" + suffix
                        + "\",\"content\":\"hello %_ world\",\"contentFormat\":\"MARKDOWN\",\"tags\":[\"a\",\"b\"]}",
                true);
        assertThat(article.path("code").asInt()).isZero();
        long articleId = article.path("data").path("id").asLong();
        assertThat(article.path("data").path("status").asText()).isEqualTo("DRAFT");

        JsonNode firstGet = postJson("/api/oa/kbArticle/Get", "{\"id\":" + articleId + "}", false);
        assertThat(firstGet.path("code").asInt()).isZero();
        assertThat(firstGet.path("data").path("viewCount").asLong()).isEqualTo(1L);
        JsonNode secondGet = postJson("/api/oa/kbArticle/Get", "{\"id\":" + articleId + "}", false);
        assertThat(secondGet.path("data").path("viewCount").asLong()).isEqualTo(2L);

        JsonNode searchDraft = postJson("/api/oa/kbArticle/Search",
                "{\"kbId\":" + kbId + ",\"keyword\":\"文章-" + suffix + "\",\"pageNum\":1,\"pageSize\":10}", true);
        assertThat(searchDraft.path("code").asInt()).isZero();
        assertThat(searchDraft.path("data").path("total").asLong()).isZero();

        JsonNode emptySearch = postJson("/api/oa/kbArticle/Search", "{}", true);
        assertThat(emptySearch.path("code").asInt()).isEqualTo(26058);

        JsonNode publish = postJson("/api/oa/kbArticle/Publish", "{\"id\":" + articleId + "}", true);
        assertThat(publish.path("code").asInt()).isZero();
        assertThat(publish.path("data").path("status").asText()).isEqualTo("PUBLISHED");
        assertThat(publish.path("data").path("publishedAt").isNull()).isFalse();

        JsonNode search = postJson("/api/oa/kbArticle/Search",
                "{\"kbId\":" + kbId + ",\"keyword\":\"文章-" + suffix + "\",\"pageNum\":1,\"pageSize\":10}", true);
        assertThat(search.path("data").path("total").asLong()).isGreaterThanOrEqualTo(1L);

        JsonNode literalSearch = postJson("/api/oa/kbArticle/Search",
                "{\"kbId\":" + kbId + ",\"keyword\":\"hello %_ world\",\"pageNum\":1,\"pageSize\":10}", true);
        assertThat(literalSearch.path("code").asInt()).isZero();
        assertThat(literalSearch.path("data").path("total").asLong()).isEqualTo(1L);

        JsonNode subtreePage = postJson("/api/oa/kbArticle/GetPage",
                "{\"kbId\":" + kbId + ",\"categoryId\":" + rootCatId + ",\"pageNum\":1,\"pageSize\":10}", false);
        assertThat(subtreePage.path("code").asInt()).isZero();
        assertThat(subtreePage.path("data").path("records").toString()).contains(String.valueOf(articleId));

        JsonNode deleteCategoryWithArticle = postJson("/api/oa/kbCategory/Delete",
                "{\"id\":" + childCatId + "}", true);
        assertThat(deleteCategoryWithArticle.path("code").asInt()).isEqualTo(26054);

        JsonNode archive = postJson("/api/oa/kbArticle/Archive", "{\"id\":" + articleId + "}", true);
        assertThat(archive.path("data").path("status").asText()).isEqualTo("ARCHIVED");
        JsonNode searchArchived = postJson("/api/oa/kbArticle/Search",
                "{\"kbId\":" + kbId + ",\"keyword\":\"文章-" + suffix + "\"}", true);
        assertThat(searchArchived.path("data").path("total").asLong()).isZero();

        JsonNode republish = postJson("/api/oa/kbArticle/Publish", "{\"id\":" + articleId + "}", true);
        assertThat(republish.path("data").path("status").asText()).isEqualTo("PUBLISHED");

        JsonNode deleteArticle = postJson("/api/oa/kbArticle/Delete", "{\"id\":" + articleId + "}", true);
        assertThat(deleteArticle.path("code").asInt()).isZero();
        assertThat(postJson("/api/oa/kbCategory/Delete", "{\"id\":" + childCatId + "}", true)
                .path("code").asInt()).isZero();
        assertThat(postJson("/api/oa/kbCategory/Delete", "{\"id\":" + rootCatId + "}", true)
                .path("code").asInt()).isZero();

        JsonNode disable = postJson("/api/oa/kb/ChangeStatus",
                "{\"id\":" + kbId + ",\"status\":\"DISABLED\"}", true);
        assertThat(disable.path("code").asInt()).isZero();
        assertThat(disable.path("data").path("status").asText()).isEqualTo("DISABLED");
        JsonNode ownerPage = postJson("/api/oa/kb/GetPage",
                "{\"keyword\":\"IT知识库-" + suffix + "\"}", false);
        assertThat(ownerPage.path("data").path("records").toString()).contains(String.valueOf(kbId));
        postJson("/api/oa/kb/ChangeStatus", "{\"id\":" + kbId + ",\"status\":\"ACTIVE\"}", true);

        long otherKbId = 9_000_000_000_000_000_000L + (Math.abs(UUID.randomUUID().hashCode()) % 1_000_000L);
        jdbc.update("insert into eaio_oa.kb(id,name,description,org_id,owner_id,visibility,status,"
                + "created_at,created_by,updated_at,updated_by,version,deleted) values "
                + "(?,?,?,1,990000000001,'PRIVATE','ACTIVE',now(),0,now(),0,0,false)",
                otherKbId, "他人私密库-" + suffix, null);
        JsonNode otherTree = postJson("/api/oa/kbCategory/GetTree", "{\"kbId\":" + otherKbId + "}", false);
        assertThat(otherTree.path("code").asInt()).isEqualTo(26051);
        JsonNode otherPage = postJson("/api/oa/kb/GetPage",
                "{\"keyword\":\"他人私密库-" + suffix + "\"}", false);
        assertThat(otherPage.path("data").path("total").asLong()).isZero();

        ItSecurityConfig.setLimitedAuthorities(List.of());
        JsonNode denied = postJson("/api/oa/kb/GetPage", "{}", false);
        assertThat(denied.path("code").asInt()).isEqualTo(10403);
    }

    private JsonNode findById(JsonNode array, long id) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        return null;
    }

    private JsonNode postJson(String path, String body, boolean withKey) throws IOException {
        RestClient.RequestBodySpec spec = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (withKey) {
            spec = spec.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        String response = spec.body(body).retrieve().body(String.class);
        return new ObjectMapper().readTree(response);
    }
}

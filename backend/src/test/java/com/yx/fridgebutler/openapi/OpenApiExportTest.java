package com.yx.fridgebutler.openapi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OpenAPI 契约导出与关键结构断言测试。
 * <p>
 * 使用 H2 内存数据库与测试属性启动完整上下文，不依赖本地 MySQL、邮件、DeepSeek 以及
 * backend/.env 文件。常规测试仅做断言；当传入系统属性 openapi.export 时，将接口契约
 * 写入指定路径，用于生成前端 Orval 使用的快照文件。
 * </p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:openapi_export;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "jwt.expiration=3600000",
        "jwt.remember-me-expiration=2592000000",
        "spring.mail.host=localhost",
        "spring.mail.port=2525",
        "spring.mail.username=test",
        "spring.mail.password=test",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "system.admin.auto-init.enabled=false",
        "system.data.init.enabled=false",
        "system.role.init.enabled=false",
        "system.badge.retrofit.enabled=false",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=false",
        "springdoc.writer-with-default-pretty-printer=true",
        "springdoc.writer-with-order-by-keys=true",
        "logging.level.com.yx.fridgebutler=WARN"
})
@AutoConfigureMockMvc
class OpenApiExportTest {

    /** MockMvc 测试客户端 */
    @Autowired
    private MockMvc mockMvc;

    /**
     * 获取 OpenAPI 文档，断言关键结构与查询参数展开，并按需写出快照文件。
     *
     * @throws Exception 请求或文件写入异常
     */
    @Test
    void exportsOpenApiContractAndValidatesKeyOperations() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(body);
        assertThat(root.path("openapi").asString()).startsWith("3.");
        assertThat(root.path("info").path("title").asString()).isNotBlank();
        assertThat(body).doesNotContain("localhost");
        assertThat(root.path("servers").toString()).contains("/api");

        JsonNode paths = root.path("paths");
        assertThat(paths.has("/fridge/list")).isTrue();
        assertThat(paths.has("/admin/users")).isTrue();
        assertThat(paths.has("/auth/forgot-password")).isFalse();
        assertThat(paths.has("/activation-key/status")).isFalse();
        assertThat(paths.has("/daily-tip/by-date")).isFalse();
        assertThat(paths.has("/item/category/detail/{id}")).isFalse();
        assertThat(paths.path("/item/recognize-image").has("post")).isTrue();
        assertThat(paths.path("/item/recognize-image").path("post").path("requestBody").toString())
                .contains("ItemImageRecognitionRequest");
        assertThat(paths.path("/admin/ai/config").has("get")).isTrue();
        assertThat(paths.path("/admin/ai/config/chat").has("put")).isTrue();
        assertThat(paths.path("/admin/ai/config/vision").has("put")).isTrue();
        assertThat(paths.has("/purchase/template/{id}/use")).isFalse();
        assertThat(paths.has("/purchase/template/from-plan")).isTrue();
        assertThat(paths.path("/purchase/template/{id}").has("put")).isTrue();
        assertThat(paths.has("/captcha/generate")).isFalse();
        assertThat(paths.has("/captcha/verify")).isFalse();
        assertThat(paths.has("/ai/chat/stream")).isFalse();

        assertThat(paths.path("/auth/wechat/login").has("post")).isTrue();
        assertThat(paths.has("/auth/wechat/bind-phone")).isFalse();
        assertThat(paths.path("/auth/wechat/bind-email/captcha").has("post")).isTrue();
        assertThat(paths.path("/auth/wechat/bind-email").has("post")).isTrue();
        assertThat(paths.path("/auth/wechat/register").has("post")).isTrue();
        assertThat(paths.path("/auth/wechat/login").path("post").path("requestBody").toString())
                .contains("WechatLoginRequest");
        assertThat(paths.path("/auth/wechat/bind-email/captcha").path("post").path("requestBody").toString())
                .contains("WechatBindEmailCaptchaRequest");
        assertThat(paths.path("/auth/wechat/bind-email").path("post").path("requestBody").toString())
                .contains("WechatBindEmailRequest");
        assertThat(paths.path("/auth/wechat/register").path("post").path("requestBody").toString())
                .contains("WechatRegisterRequest");

        JsonNode wechatLoginSchema = root.path("components").path("schemas")
                .path("WechatLoginVO").path("properties");
        assertThat(wechatLoginSchema.has("needBindAccount")).isTrue();
        assertThat(wechatLoginSchema.has("bindTicket")).isTrue();
        assertThat(wechatLoginSchema.has("bindTicketExpireTime")).isTrue();
        assertThat(wechatLoginSchema.has("login")).isTrue();

        assertQueryParams(paths, "/admin/users", "get", "keyword", "status", "sortField", "sortOrder", "page", "size");
        assertQueryParams(paths, "/admin/logs", "get", "keyword", "method", "statusCode", "startDate", "endDate", "page", "size");
        assertQueryParams(paths, "/admin/activation-keys", "get", "keyword", "status", "page", "size");
        assertQueryParams(paths, "/admin/notification/important", "get", "page", "size");
        assertQueryParams(paths, "/notification/list", "get", "type", "status", "page", "size");
        assertQueryParams(paths, "/gamification/exp-log", "get", "page", "size");

        // Java Byte 状态字段在 JSON 中为数值，确保 OpenAPI 映射为 integer 而非 string(byte)
        JsonNode planStatusSchema = root.path("components").path("schemas")
                .path("PurchasePlanVO").path("properties").path("planStatus");
        assertThat(planStatusSchema.path("type").asString()).isEqualTo("integer");
        JsonNode planStatusParam = root.path("paths").path("/purchase/plan").path("get")
                .path("parameters").get(0);
        assertThat(planStatusParam.path("name").asString()).isEqualTo("planStatus");
        assertThat(planStatusParam.path("schema").path("type").asString()).isEqualTo("integer");

        String exportPath = System.getProperty("openapi.export");
        if (exportPath != null && !exportPath.isBlank()) {
            Path target = Path.of(exportPath).toAbsolutePath().normalize();
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.writeString(target, body.endsWith("\n") ? body : body + "\n", StandardCharsets.UTF_8);
        }
    }

    /**
     * 断言指定 GET 接口的查询参数已扁平展开为独立 query 参数。
     *
     * @param paths          OpenAPI paths 节点
     * @param path           接口路径
     * @param method         HTTP 方法
     * @param expectedNames  预期存在的参数名
     */
    private static void assertQueryParams(JsonNode paths, String path, String method, String... expectedNames) {
        JsonNode operation = paths.path(path).path(method);
        assertThat(operation.isMissingNode())
                .as("接口 %s %s 应存在于 OpenAPI 文档", method, path)
                .isFalse();

        List<String> queryParamNames = new ArrayList<>();
        for (JsonNode parameter : operation.path("parameters")) {
            if ("query".equals(parameter.path("in").asString())) {
                queryParamNames.add(parameter.path("name").asString());
                assertThat(parameter.path("schema").isObject())
                        .as("查询参数 %s 应包含 schema", parameter.path("name").asString())
                        .isTrue();
            }
        }
        assertThat(queryParamNames).contains(expectedNames);
        assertThat(queryParamNames).doesNotContain("request");
    }
}

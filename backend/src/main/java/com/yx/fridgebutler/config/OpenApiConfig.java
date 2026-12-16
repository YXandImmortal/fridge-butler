package com.yx.fridgebutler.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * OpenAPI 接口契约配置。
 * <p>
 * 定义接口文档的基础信息与 JWT Bearer 鉴权方案，供 Swagger UI 调试以及前端 Orval
 * 从 OpenAPI 快照生成类型化客户端使用。此处配置仅影响接口文档，不改变运行时鉴权逻辑。
 * </p>
 */
@Configuration
public class OpenApiConfig {

    /** 系统版本号，来自 system.version 配置 */
    @Value("${system.version}")
    private String systemVersion;

    /**
     * 构建 OpenAPI 文档元信息与安全方案。
     *
     * @return OpenAPI 文档配置
     */
    @Bean
    public OpenAPI fridgeButlerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("智鲜·引擎 API")
                        .version(systemVersion)
                        .description("冰箱食材管理与智能助手后端接口契约，供 Swagger UI 调试与前端 Orval 生成客户端使用。"))
                .servers(List.of(new Server()
                        .url("/api")
                        .description("接口基础路径，对应 server.servlet.context-path")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}

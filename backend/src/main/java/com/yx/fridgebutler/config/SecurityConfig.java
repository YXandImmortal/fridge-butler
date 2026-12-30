package com.yx.fridgebutler.config;

import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.vo.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import jakarta.servlet.DispatcherType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Spring Security 安全配置类
 * <p>
 * 配置系统的安全策略，包括：
 * <ul>
 *     <li>跨域（CORS）配置</li>
 *     <li>密码加密器</li>
 *     <li>请求授权规则</li>
 *     <li>JWT 认证过滤器集成</li>
 *     <li>会话管理策略（无状态）</li>
 * </ul>
 * </p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * JWT 认证过滤器
     */
    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;


    /**
     * 配置密码编码器
     *
     * @return BCrypt 密码编码器实例，用于用户密码的加密和校验
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 允许跨域访问的来源列表，从配置项 cors.allowed-origins 读取
     */
    @Value("${cors.allowed-origins:http://localhost:5173,http://10.0.2.2:8081}")
    private String allowedOrigins;

    /**
     * 是否开启 OpenAPI JSON 文档端点（仅开启时允许匿名访问）
     */
    @Value("${springdoc.api-docs.enabled:false}")
    private boolean apiDocsEnabled;

    /**
     * 是否开启 Swagger UI 页面（仅开启时允许匿名访问）
     */
    @Value("${springdoc.swagger-ui.enabled:false}")
    private boolean swaggerUiEnabled;

    /**
     * 配置跨域资源共享（CORS）
     *
     * @return CORS 配置源，定义了允许的来源、方法、请求头和暴露的响应头
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList(allowedOrigins.split(",")));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With", "X-Captcha-Id"));
        configuration.setExposedHeaders(List.of("X-Captcha-Id"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * 配置安全过滤器链
     * <p>
     * 定义系统的安全规则：
     * <ul>
     *     <li>启用 CORS 支持</li>
     *     <li>禁用 CSRF 防护（适用于前后端分离的无状态认证）</li>
     *     <li>使用无状态会话管理</li>
     *     <li>允许认证、系统信息、验证码生成相关接口匿名访问</li>
     *     <li>其他所有请求需要认证</li>
     *     <li>在用户名密码认证过滤器之前添加 JWT 认证过滤器</li>
     * </ul>
     * </p>
     *
     * @param http HTTP 安全构建器
     * @return 配置完成的安全过滤器链
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    List<String> publicPaths = new ArrayList<>(List.of(
                            "/auth/**", "/system/**", "/captcha/generate", "/daily-tip/today",
                            "/report/unsubscribe"));
                    // 仅在对应文档开关开启时放行接口文档路径，生产环境默认关闭且不匿名放行
                    if (apiDocsEnabled) {
                        publicPaths.add("/v3/api-docs/**");
                    }
                    if (swaggerUiEnabled) {
                        publicPaths.add("/swagger-ui.html");
                        publicPaths.add("/swagger-ui/**");
                    }
                    auth.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                            .requestMatchers(publicPaths.toArray(new String[0])).permitAll()
                            .requestMatchers("/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                            .requestMatchers("/actuator", "/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/**").hasRole("SUPER_ADMIN")
                            .requestMatchers("/admin/**").hasRole("SUPER_ADMIN")
                            .anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler((_, response, _) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            Result<Void> result = Result.error(ResultCode.FORBIDDEN);
                            response.getWriter().write(JSONUtil.toJsonStr(result));
                        })
                        .authenticationEntryPoint((_, response, _) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            Result<Void> result = Result.error(ResultCode.UNAUTHORIZED);
                            response.getWriter().write(JSONUtil.toJsonStr(result));
                        })
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
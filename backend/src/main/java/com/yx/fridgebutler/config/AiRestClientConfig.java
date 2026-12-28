package com.yx.fridgebutler.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * AI 大模型调用配置类。
 * <p>提供调用各厂商 OpenAI 兼容接口所需的 RestClient Bean，连接与读取超时可通过配置调整。</p>
 */
@Configuration
public class AiRestClientConfig {

    /**
     * 创建用于调用 AI API 的 RestClient。
     *
     * @param connectTimeoutMs 连接超时（毫秒）
     * @param readTimeoutMs    读取超时（毫秒）
     * @return RestClient 实例
     */
    @Bean
    public RestClient aiRestClient(
            @Value("${ai.http.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${ai.http.read-timeout-ms:180000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }
}

package com.yx.fridgebutler.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * AI 大模型调用配置类。
 * <p>提供调用各厂商 OpenAI 兼容接口所需的 RestClient Bean。</p>
 */
@Configuration
public class DeepSeekConfig {

    /**
     * 创建用于调用 AI API 的 RestClient。
     *
     * @return RestClient 实例
     */
    @Bean
    public RestClient deepSeekRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(180000);
        return RestClient.builder().requestFactory(factory).build();
    }
}

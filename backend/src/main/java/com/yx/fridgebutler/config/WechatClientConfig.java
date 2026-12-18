package com.yx.fridgebutler.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 微信小程序服务端 HTTP 客户端配置。
 */
@Configuration
public class WechatClientConfig {

    /**
     * 创建微信小程序专用的短超时 RestClient。
     *
     * @param properties 微信小程序配置
     * @return RestClient 实例
     */
    @Bean
    public RestClient wechatRestClient(WechatMiniProgramProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(factory)
                .build();
    }
}

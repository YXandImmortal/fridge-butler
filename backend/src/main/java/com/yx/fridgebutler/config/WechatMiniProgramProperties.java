package com.yx.fridgebutler.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 微信小程序接入配置。
 * <p>默认关闭；AppID/AppSecret 通过环境变量或 .env 注入，禁止写入代码或日志。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "wechat.miniprogram")
public class WechatMiniProgramProperties {

    /** 是否启用微信小程序登录 */
    private boolean enabled = false;

    /** 小程序 AppID */
    private String appId = "";

    /** 小程序 AppSecret */
    private String appSecret = "";

    /** 微信 API 基础地址 */
    private String baseUrl = "https://api.weixin.qq.com";

    /** 绑定票据有效期（秒） */
    private long bindTicketTtlSeconds = 300L;

    /** 绑定票据最大尝试次数 */
    private int bindTicketMaxAttempts = 5;

    /** 每个 IP 每分钟最大请求次数 */
    private int rateLimitPerMinute = 60;

    /** 连接超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** 读取超时（毫秒） */
    private int readTimeoutMs = 5000;
}

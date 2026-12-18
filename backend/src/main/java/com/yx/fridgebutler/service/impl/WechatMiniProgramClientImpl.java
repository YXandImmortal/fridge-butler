package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.function.LongSupplier;

/**
 * 微信小程序服务端接口客户端实现。
 * <p>负责 code2Session、access_token 内存缓存与手机号换取；不保存、不记录 session_key。</p>
 */
@Slf4j
@Service
public class WechatMiniProgramClientImpl implements WechatMiniProgramClient {

    /** access_token 提前刷新间隔（秒） */
    private static final long TOKEN_REFRESH_MARGIN_SECONDS = 300L;
    /** 微信 token 失效错误码 */
    private static final int INVALID_TOKEN_ERRCODE = 40001;
    /** 微信 token 过期错误码 */
    private static final int EXPIRED_TOKEN_ERRCODE = 42001;

    private final RestClient restClient;
    private final WechatMiniProgramProperties properties;
    private final LongSupplier nowMillisProvider;
    private final Object tokenLock = new Object();

    private volatile String cachedAccessToken;
    private volatile long accessTokenExpiresAtMillis;

    @Autowired
    public WechatMiniProgramClientImpl(@Qualifier("wechatRestClient") RestClient restClient,
                                       WechatMiniProgramProperties properties) {
        this(restClient, properties, System::currentTimeMillis);
    }

    /**
     * 包级可见构造器，便于单元测试注入可控时间。
     */
    WechatMiniProgramClientImpl(RestClient restClient,
                                WechatMiniProgramProperties properties,
                                LongSupplier nowMillisProvider) {
        this.restClient = restClient;
        this.properties = properties;
        this.nowMillisProvider = nowMillisProvider;
    }

    @Override
    public WechatSession code2Session(String code) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/sns/jscode2session")
                            .queryParam("appid", properties.getAppId())
                            .queryParam("secret", properties.getAppSecret())
                            .queryParam("js_code", code)
                            .queryParam("grant_type", "authorization_code")
                            .build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });
            if (body == null) {
                throw BusinessException.wechatLoginFailed();
            }
            int errcode = toInt(body.get("errcode"), 0);
            if (errcode != 0) {
                log.warn("微信 code2Session 失败：errcode={} errmsg={}", errcode, truncate(asString(body.get("errmsg"))));
                throw BusinessException.wechatLoginFailed();
            }
            String openid = asString(body.get("openid"));
            if (openid.isBlank()) {
                log.warn("微信 code2Session 响应缺少 openid");
                throw BusinessException.wechatLoginFailed();
            }
            String unionid = asString(body.get("unionid"));
            return new WechatSession(openid, unionid.isBlank() ? null : unionid);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("微信 code2Session 调用异常：{}", e.getClass().getSimpleName());
            throw BusinessException.wechatLoginFailed();
        }
    }

    @Override
    public String getPhoneNumber(String phoneCode) {
        for (int attempt = 0; attempt < 2; attempt++) {
            String accessToken = getAccessToken();
            try {
                Map<String, Object> body = restClient.post()
                        .uri(uriBuilder -> uriBuilder
                                .path("/wxa/business/getuserphonenumber")
                                .queryParam("access_token", accessToken)
                                .build())
                        .body(Map.of("code", phoneCode))
                        .retrieve()
                        .body(new ParameterizedTypeReference<Map<String, Object>>() {
                        });
                if (body == null) {
                    throw BusinessException.wechatPhoneFailed();
                }
                int errcode = toInt(body.get("errcode"), -1);
                if ((errcode == INVALID_TOKEN_ERRCODE || errcode == EXPIRED_TOKEN_ERRCODE) && attempt == 0) {
                    invalidateAccessToken(accessToken);
                    continue;
                }
                if (errcode != 0) {
                    log.warn("微信手机号换取失败：errcode={} errmsg={}", errcode, truncate(asString(body.get("errmsg"))));
                    throw BusinessException.wechatPhoneFailed();
                }
                Object phoneInfoObject = body.get("phone_info");
                if (!(phoneInfoObject instanceof Map<?, ?> phoneInfo)) {
                    log.warn("微信手机号换取响应缺少 phone_info");
                    throw BusinessException.wechatPhoneFailed();
                }
                String purePhoneNumber = asString(phoneInfo.get("purePhoneNumber"));
                if (purePhoneNumber.isBlank()) {
                    log.warn("微信手机号换取响应缺少 purePhoneNumber");
                    throw BusinessException.wechatPhoneFailed();
                }
                return purePhoneNumber;
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                log.warn("微信手机号换取调用异常：{}", e.getClass().getSimpleName());
                throw BusinessException.wechatPhoneFailed();
            }
        }
        throw BusinessException.wechatPhoneFailed();
    }

    private String getAccessToken() {
        long now = nowMillisProvider.getAsLong();
        String token = cachedAccessToken;
        if (token != null && now < accessTokenExpiresAtMillis) {
            return token;
        }
        synchronized (tokenLock) {
            now = nowMillisProvider.getAsLong();
            token = cachedAccessToken;
            if (token != null && now < accessTokenExpiresAtMillis) {
                return token;
            }
            try {
                Map<String, Object> body = restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/cgi-bin/token")
                                .queryParam("grant_type", "client_credential")
                                .queryParam("appid", properties.getAppId())
                                .queryParam("secret", properties.getAppSecret())
                                .build())
                        .retrieve()
                        .body(new ParameterizedTypeReference<Map<String, Object>>() {
                        });
                if (body == null) {
                    throw BusinessException.wechatPhoneFailed();
                }
                int errcode = toInt(body.get("errcode"), 0);
                if (errcode != 0) {
                    log.warn("获取微信 access_token 失败：errcode={} errmsg={}",
                            errcode, truncate(asString(body.get("errmsg"))));
                    throw BusinessException.wechatPhoneFailed();
                }
                String accessToken = asString(body.get("access_token"));
                if (accessToken.isBlank()) {
                    log.warn("获取微信 access_token 响应缺少 access_token");
                    throw BusinessException.wechatPhoneFailed();
                }
                long expiresIn = toLong(body.get("expires_in"), 7200L);
                long validSeconds = Math.max(0L, expiresIn - TOKEN_REFRESH_MARGIN_SECONDS);
                cachedAccessToken = accessToken;
                accessTokenExpiresAtMillis = now + validSeconds * 1000L;
                return accessToken;
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                log.warn("获取微信 access_token 调用异常：{}", e.getClass().getSimpleName());
                throw BusinessException.wechatPhoneFailed();
            }
        }
    }

    private void invalidateAccessToken(String usedToken) {
        synchronized (tokenLock) {
            if (usedToken != null && usedToken.equals(cachedAccessToken)) {
                cachedAccessToken = null;
                accessTokenExpiresAtMillis = 0L;
            }
        }
    }

    private static int toInt(Object value, int defaultValue) {
        return value instanceof Number number ? number.intValue() : defaultValue;
    }

    private static long toLong(Object value, long defaultValue) {
        return value instanceof Number number ? number.longValue() : defaultValue;
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 100 ? value : value.substring(0, 100);
    }
}

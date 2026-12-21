package com.yx.fridgebutler.service.impl;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WechatMiniProgramClientImplTest {

    private static final String BASE_URL = "https://api.weixin.qq.com";
    private static final String APP_ID = "wx-app-test";
    private static final String APP_SECRET = "test-placeholder-secret";

    private MockRestServiceServer server;
    private AtomicLong now;
    private WechatMiniProgramClientImpl client;

    @BeforeEach
    void setUp() {
        WechatMiniProgramProperties properties = new WechatMiniProgramProperties();
        properties.setEnabled(true);
        properties.setAppId(APP_ID);
        properties.setAppSecret(APP_SECRET);
        properties.setBaseUrl(BASE_URL);

        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();
        now = new AtomicLong(1_000_000L);
        client = new WechatMiniProgramClientImpl(restClient, properties, JsonMapper.builder().build(), now::get);
    }

    @AfterEach
    void tearDown() {
        server.verify();
    }

    @Test
    void shouldCode2SessionAndReturnOpenidAndUnionid() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=login-code-1&grant_type=authorization_code"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"openid":"openid-1","session_key":"not-persisted","unionid":"union-1"}
                        """, MediaType.TEXT_PLAIN));

        WechatSession session = client.code2Session("login-code-1");

        assertThat(session.openid()).isEqualTo("openid-1");
        assertThat(session.unionid()).isEqualTo("union-1");
    }

    @Test
    void shouldReturnNullUnionidWhenWechatResponseOmitsIt() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=login-code-2&grant_type=authorization_code"))
                .andRespond(withSuccess("{\"openid\":\"openid-2\"}", MediaType.APPLICATION_JSON));

        WechatSession session = client.code2Session("login-code-2");

        assertThat(session.openid()).isEqualTo("openid-2");
        assertThat(session.unionid()).isNull();
    }

    @Test
    void shouldGetPhoneNumberWhenWechatResponseUsesTextPlainContentType() {
        expectToken("token-placeholder-1");
        server.expect(requestTo(BASE_URL + "/wxa/business/getuserphonenumber?access_token=token-placeholder-1"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.code").value("phone-code-1"))
                .andRespond(withSuccess("{\"errcode\":0,\"phone_info\":{\"purePhoneNumber\":\"13900000001\"}}",
                        MediaType.TEXT_PLAIN));

        assertThat(client.getPhoneNumber("phone-code-1")).isEqualTo("13900000001");
    }

    @Test
    void shouldRejectCode2SessionWhenWechatReturnsInvalidJson() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=invalid-json-code&grant_type=authorization_code"))
                .andRespond(withSuccess("<html>bad gateway</html>", MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> client.code2Session("invalid-json-code"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatLoginFailed().getMessage());
    }

    @Test
    void shouldRejectCode2SessionWhenWechatReturnsErrorCode() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=bad-code&grant_type=authorization_code"))
                .andRespond(withSuccess("{\"errcode\":40029,\"errmsg\":\"invalid code\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.code2Session("bad-code"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatLoginFailed().getMessage());
    }

    @Test
    void shouldRejectCode2SessionWhenOpenidMissing() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=empty-openid&grant_type=authorization_code"))
                .andRespond(withSuccess("{\"unionid\":\"union-x\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.code2Session("empty-openid"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatLoginFailed().getMessage());
    }

    @Test
    void shouldMapCode2SessionTimeoutToWechatLoginFailed() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=timeout-code&grant_type=authorization_code"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.code2Session("timeout-code"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatLoginFailed().getMessage());
    }

    @Test
    void shouldGetPhoneNumberAndCacheAccessToken() {
        expectToken("token-placeholder-1");
        expectPhoneRequest("token-placeholder-1", "phone-code-1", "13900000001");
        expectPhoneRequest("token-placeholder-1", "phone-code-2", "13900000002");

        assertThat(client.getPhoneNumber("phone-code-1")).isEqualTo("13900000001");
        assertThat(client.getPhoneNumber("phone-code-2")).isEqualTo("13900000002");
    }

    @Test
    void shouldRefreshAccessTokenAfterExpiry() {
        expectToken("token-placeholder-1");
        expectPhoneRequest("token-placeholder-1", "phone-code-1", "13900000001");
        expectToken("token-placeholder-2");
        expectPhoneRequest("token-placeholder-2", "phone-code-2", "13900000002");

        assertThat(client.getPhoneNumber("phone-code-1")).isEqualTo("13900000001");
        now.addAndGet(7_200_000L);
        assertThat(client.getPhoneNumber("phone-code-2")).isEqualTo("13900000002");
    }

    @Test
    void shouldInvalidateCachedAccessTokenAndRetryOnceOn40001() {
        expectToken("token-placeholder-old");
        server.expect(requestTo(BASE_URL + "/wxa/business/getuserphonenumber?access_token=token-placeholder-old"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.code").value("phone-code-1"))
                .andRespond(withSuccess("{\"errcode\":40001,\"errmsg\":\"invalid credential\"}",
                        MediaType.APPLICATION_JSON));
        expectToken("token-placeholder-new");
        expectPhoneRequest("token-placeholder-new", "phone-code-1", "13900000001");

        assertThat(client.getPhoneNumber("phone-code-1")).isEqualTo("13900000001");
    }

    @Test
    void shouldRejectPhoneNumberWhenTokenEndpointFails() {
        server.expect(requestTo(BASE_URL + "/cgi-bin/token?grant_type=client_credential&appid=" + APP_ID
                        + "&secret=" + APP_SECRET))
                .andRespond(withSuccess("{\"errcode\":40013,\"errmsg\":\"invalid appid\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getPhoneNumber("phone-code-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneFailed().getMessage());
    }

    @Test
    void shouldRejectPhoneNumberWhenPhoneInfoMissing() {
        expectToken("token-placeholder-1");
        server.expect(requestTo(BASE_URL + "/wxa/business/getuserphonenumber?access_token=token-placeholder-1"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.code").value("phone-code-1"))
                .andRespond(withSuccess("{\"errcode\":0}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getPhoneNumber("phone-code-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneFailed().getMessage());
    }

    @Test
    void shouldMapPhoneRequestTimeoutToWechatPhoneFailed() {
        expectToken("token-placeholder-1");
        server.expect(requestTo(BASE_URL + "/wxa/business/getuserphonenumber?access_token=token-placeholder-1"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.getPhoneNumber("phone-code-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneFailed().getMessage());
    }

    @Test
    void shouldNotLeakSecretOrTemporaryCodesInLogs() {
        server.expect(requestTo(BASE_URL + "/sns/jscode2session?appid=" + APP_ID
                        + "&secret=" + APP_SECRET + "&js_code=temporary-login-code&grant_type=authorization_code"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        Logger logger = (Logger) LoggerFactory.getLogger(WechatMiniProgramClientImpl.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertThatThrownBy(() -> client.code2Session("temporary-login-code"))
                    .isInstanceOf(BusinessException.class);
            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .noneMatch(message -> message.contains(APP_SECRET)
                            || message.contains("temporary-login-code")
                            || message.contains("token-placeholder")
                            || message.contains("session_key"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private void expectToken(String token) {
        server.expect(requestTo(BASE_URL + "/cgi-bin/token?grant_type=client_credential&appid=" + APP_ID
                        + "&secret=" + APP_SECRET))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"access_token\":\"" + token + "\",\"expires_in\":7200}",
                        MediaType.APPLICATION_JSON));
    }

    private void expectPhoneRequest(String token, String phoneCode, String phone) {
        server.expect(requestTo(BASE_URL + "/wxa/business/getuserphonenumber?access_token=" + token))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.code").value(phoneCode))
                .andRespond(withSuccess("{\"errcode\":0,\"phone_info\":{\"purePhoneNumber\":\""
                                + phone + "\",\"phoneNumber\":\"+86" + phone + "\",\"countryCode\":\"86\"}}",
                        MediaType.APPLICATION_JSON));
    }
}

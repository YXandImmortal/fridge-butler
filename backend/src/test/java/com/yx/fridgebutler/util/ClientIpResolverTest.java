package com.yx.fridgebutler.util;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 客户端 IP 解析工具测试。
 */
@ExtendWith(MockitoExtension.class)
class ClientIpResolverTest {

    @Mock
    private HttpServletRequest request;

    @Test
    void shouldPreferForwardedForHeader() {
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.9");

        assertThat(ClientIpResolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void shouldTakeFirstIpFromForwardedForChain() {
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.9, 10.0.0.1, 10.0.0.2");

        assertThat(ClientIpResolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void shouldFallbackToProxyHeadersThenRemoteAddr() {
        when(request.getHeader("X-Forwarded-For")).thenReturn("unknown");
        when(request.getHeader("Proxy-Client-IP")).thenReturn("  ");
        when(request.getHeader("WL-Proxy-Client-IP")).thenReturn("198.51.100.7");

        assertThat(ClientIpResolver.resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void shouldFallbackToRemoteAddrWhenNoHeaderAvailable() {
        when(request.getRemoteAddr()).thenReturn("192.0.2.10");

        assertThat(ClientIpResolver.resolve(request)).isEqualTo("192.0.2.10");
    }

    @Test
    void shouldReturnUnknownWhenNothingAvailable() {
        assertThat(ClientIpResolver.resolve(request)).isEqualTo("unknown");
    }

    @Test
    void shouldReturnUnknownForNullRequest() {
        assertThat(ClientIpResolver.resolve(null)).isEqualTo("unknown");
    }
}

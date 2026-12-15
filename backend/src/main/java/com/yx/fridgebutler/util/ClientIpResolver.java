package com.yx.fridgebutler.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 解析工具。
 * <p>依次读取 X-Forwarded-For、Proxy-Client-IP、WL-Proxy-Client-IP 请求头，
 * 均不可用时回退到 RemoteAddr；X-Forwarded-For 含多个 IP 时取第一个。</p>
 */
public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    /**
     * 解析客户端 IP。
     *
     * @param request HTTP 请求，可为 null
     * @return 客户端 IP，无法识别时返回 "unknown"
     */
    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String ip = firstUsable(request.getHeader("X-Forwarded-For"),
                request.getHeader("Proxy-Client-IP"),
                request.getHeader("WL-Proxy-Client-IP"),
                request.getRemoteAddr());
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return (ip == null || ip.isBlank()) ? "unknown" : ip;
    }

    private static String firstUsable(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank() && !"unknown".equalsIgnoreCase(candidate)) {
                return candidate;
            }
        }
        return null;
    }
}

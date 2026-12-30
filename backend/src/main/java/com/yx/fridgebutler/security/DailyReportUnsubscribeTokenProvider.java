package com.yx.fridgebutler.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;

/**
 * 每日冰箱报告退订 token 提供者。
 * <p>使用 HMAC-SHA256 对「用户ID + 用途 + 过期时间」签名，token 形如
 * {@code base64url(payload).base64url(signature)}。刻意不与登录 JWT 共用，
 * 避免退订链接被伪造或与登录凭证混淆。</p>
 */
@Slf4j
@Component
public class DailyReportUnsubscribeTokenProvider {

    /** 退订用途标识。 */
    public static final String PURPOSE = "DAILY_REPORT_UNSUBSCRIBE";

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final long DEFAULT_TTL_DAYS = 30L;

    private final byte[] secret;
    private final long ttlDays;

    /**
     * 构造退订 token 提供者。
     *
     * @param dedicatedSecret 专用密钥（{@code report.unsubscribe-secret}），为空时回退到 {@code jwt.secret}
     * @param jwtSecret       登录 JWT 密钥，作为专用密钥为空时的回退
     * @param ttlDays         token 有效天数，小于等于 0 时使用默认 30 天
     */
    public DailyReportUnsubscribeTokenProvider(
            @Value("${report.unsubscribe-secret:}") String dedicatedSecret,
            @Value("${jwt.secret:}") String jwtSecret,
            @Value("${report.unsubscribe-token-ttl-days:30}") long ttlDays) {
        String resolved = (dedicatedSecret != null && !dedicatedSecret.isBlank()) ? dedicatedSecret : jwtSecret;
        this.secret = (resolved == null || resolved.isBlank())
                ? new byte[0]
                : resolved.getBytes(StandardCharsets.UTF_8);
        this.ttlDays = ttlDays > 0 ? ttlDays : DEFAULT_TTL_DAYS;
        if (this.secret.length == 0) {
            log.warn("退订 token 密钥未配置（report.unsubscribe-secret 与 jwt.secret 均为空），退订链接将不可用");
        }
    }

    /**
     * 生成退订 token。
     *
     * @param userId 用户ID
     * @return token 字符串；密钥未配置或用户ID为空时返回 null
     */
    public String generateToken(Long userId) {
        if (userId == null || secret.length == 0) {
            return null;
        }
        long expireAt = Instant.now().plus(ttlDays, ChronoUnit.DAYS).getEpochSecond();
        String payload = userId + ":" + PURPOSE + ":" + expireAt;
        String encodedPayload = ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encodedPayload + "." + sign(encodedPayload);
    }

    /**
     * 解析并校验退订 token。
     *
     * @param token token 字符串
     * @return 用户ID；签名不匹配、用途不符、已过期或格式错误时为空
     */
    public Optional<Long> parseUserId(String token) {
        if (token == null || token.isBlank() || secret.length == 0) {
            return Optional.empty();
        }
        int separator = token.indexOf('.');
        if (separator <= 0 || separator == token.length() - 1) {
            return Optional.empty();
        }
        String encodedPayload = token.substring(0, separator);
        String signature = token.substring(separator + 1);
        if (!MessageDigest.isEqual(sign(encodedPayload).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        String payload;
        try {
            payload = new String(DECODER.decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String[] parts = payload.split(":");
        if (parts.length != 3 || !PURPOSE.equals(parts[1])) {
            return Optional.empty();
        }
        try {
            long userId = Long.parseLong(parts[0]);
            long expireAt = Long.parseLong(parts[2]);
            if (Instant.now().getEpochSecond() > expireAt) {
                return Optional.empty();
            }
            return Optional.of(userId);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return ENCODER.encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("退订 token 签名失败", e);
        }
    }
}

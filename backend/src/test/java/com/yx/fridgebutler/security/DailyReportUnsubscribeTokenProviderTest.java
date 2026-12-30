package com.yx.fridgebutler.security;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 每日冰箱报告退订 token 测试。
 */
class DailyReportUnsubscribeTokenProviderTest {

    private static final String SECRET = "report-unsubscribe-secret";

    @Test
    void shouldGenerateAndParseToken() {
        DailyReportUnsubscribeTokenProvider provider = provider(SECRET);

        String token = provider.generateToken(42L);

        assertThat(token).isNotBlank();
        assertThat(provider.parseUserId(token)).contains(42L);
    }

    @Test
    void shouldRejectBlankAndMalformedTokens() {
        DailyReportUnsubscribeTokenProvider provider = provider(SECRET);

        assertThat(provider.parseUserId(null)).isEmpty();
        assertThat(provider.parseUserId("   ")).isEmpty();
        assertThat(provider.parseUserId("no-separator")).isEmpty();
        assertThat(provider.parseUserId(".signature")).isEmpty();
        assertThat(provider.parseUserId("payload.")).isEmpty();
    }

    @Test
    void shouldRejectTamperedAndForeignSecretTokens() {
        DailyReportUnsubscribeTokenProvider provider = provider(SECRET);
        DailyReportUnsubscribeTokenProvider other = provider("another-secret");
        String token = provider.generateToken(42L);

        String tampered = token.substring(0, token.length() - 1) + "x";

        assertThat(provider.parseUserId(tampered)).isEmpty();
        assertThat(other.parseUserId(token)).isEmpty();
    }

    @Test
    void shouldRejectExpiredAndWrongPurposeTokens() throws Exception {
        DailyReportUnsubscribeTokenProvider provider = provider(SECRET);
        long now = Instant.now().getEpochSecond();

        String expired = craftToken("42:" + DailyReportUnsubscribeTokenProvider.PURPOSE + ":" + (now - 10), SECRET);
        String wrongPurpose = craftToken("42:OTHER_PURPOSE:" + (now + 3600), SECRET);
        String badNumber = craftToken("abc:" + DailyReportUnsubscribeTokenProvider.PURPOSE + ":" + (now + 3600), SECRET);

        assertThat(provider.parseUserId(expired)).isEmpty();
        assertThat(provider.parseUserId(wrongPurpose)).isEmpty();
        assertThat(provider.parseUserId(badNumber)).isEmpty();
    }

    @Test
    void shouldReturnNullTokenWhenSecretMissing() {
        DailyReportUnsubscribeTokenProvider provider =
                new DailyReportUnsubscribeTokenProvider("", "", 30);

        assertThat(provider.generateToken(42L)).isNull();
        assertThat(provider.parseUserId("anything.anything")).isEmpty();
    }

    @Test
    void shouldFallbackToJwtSecretWhenDedicatedSecretBlank() {
        DailyReportUnsubscribeTokenProvider provider =
                new DailyReportUnsubscribeTokenProvider("  ", "jwt-secret", 30);

        String token = provider.generateToken(7L);

        assertThat(token).isNotBlank();
        assertThat(provider.parseUserId(token)).contains(7L);
    }

    private DailyReportUnsubscribeTokenProvider provider(String secret) {
        return new DailyReportUnsubscribeTokenProvider(secret, "jwt-secret", 30);
    }

    private String craftToken(String payload, String secret) throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String encodedPayload = encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = encoder.encodeToString(mac.doFinal(encodedPayload.getBytes(StandardCharsets.UTF_8)));
        return encodedPayload + "." + signature;
    }
}

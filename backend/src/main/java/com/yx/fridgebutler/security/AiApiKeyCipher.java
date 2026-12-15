package com.yx.fridgebutler.security;

import com.yx.fridgebutler.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AI API 密钥加解密组件
 * <p>
 * 基于 AES-256-GCM 对管理员配置的 AI API 密钥进行加密存储与解密读取，
 * 密文格式为 Base64(IV + 密文 + GCM 认证标签)。
 * 主密钥通过配置项 {@code ai.config-encryption-key}（环境变量 {@code AI_CONFIG_SECRET}，
 * Base64 编码的 32 字节随机密钥）注入。
 * </p>
 */
@Component
public class AiApiKeyCipher {

    /**
     * GCM 模式初始化向量（IV）长度（字节）
     */
    private static final int IV_LENGTH = 12;

    /**
     * GCM 认证标签长度（位）
     */
    private static final int GCM_TAG_BITS = 128;

    /**
     * AES-256 密钥长度（字节）
     */
    private static final int AES_KEY_LENGTH = 32;

    /**
     * 用于生成随机 IV 的安全随机数生成器
     */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Base64 编码的 AES 主密钥（原始配置值）
     */
    private final String encryptionKey;

    /**
     * 构造密钥加解密组件。
     *
     * @param encryptionKey Base64 编码的 32 字节主密钥，来自配置项 {@code ai.config-encryption-key}
     */
    public AiApiKeyCipher(@Value("${ai.config-encryption-key:}") String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    /**
     * 加密 API 密钥
     * <p>每次加密生成新的随机 IV，输出 Base64 编码的 IV + 密文（含 GCM 认证标签）。</p>
     *
     * @param apiKey 明文 API 密钥（会去除首尾空白）
     * @return Base64 编码的密文
     * @throws BusinessException API 密钥为空或加密失败时抛出
     */
    public String encrypt(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw BusinessException.aiConfigError("API 密钥不能为空");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(apiKey.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            // 密文格式：IV（12 字节）+ 密文（含 GCM 认证标签），整体进行 Base64 编码
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ciphertext.length)
                    .put(iv)
                    .put(ciphertext)
                    .array());
        } catch (GeneralSecurityException e) {
            throw BusinessException.aiConfigError("API 密钥加密失败，请检查 AI_CONFIG_SECRET");
        }
    }

    /**
     * 解密 API 密钥
     *
     * @param encryptedApiKey Base64 编码的密文（IV + 密文）
     * @return 解密后的明文 API 密钥
     * @throws BusinessException 密文为空、格式错误、解密失败或主密钥配置不正确时抛出
     */
    public String decrypt(String encryptedApiKey) {
        if (encryptedApiKey == null || encryptedApiKey.isBlank()) {
            throw BusinessException.aiConfigError("API 密钥密文不存在");
        }
        try {
            // Base64 解码后前 12 字节为 IV，其余为密文（含 GCM 认证标签）
            ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(encryptedApiKey));
            if (buffer.remaining() <= IV_LENGTH) {
                throw BusinessException.aiConfigError("API 密钥密文格式错误");
            }
            byte[] iv = new byte[IV_LENGTH];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw BusinessException.aiConfigError("API 密钥解密失败，请检查 AI_CONFIG_SECRET 是否正确");
        }
    }

    /**
     * 对 API 密钥做脱敏展示
     * <p>空值返回空串；长度不超过 4 时完全隐藏；否则仅保留末尾 4 位。</p>
     *
     * @param apiKey 明文 API 密钥
     * @return 脱敏后的展示文本，如 {@code ****1234}
     */
    public static String mask(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return "";
        }
        String trimmed = apiKey.trim();
        return trimmed.length() <= 4 ? "****" : "****" + trimmed.substring(trimmed.length() - 4);
    }

    /**
     * 构建并校验 AES 密钥
     *
     * @return AES-256 密钥对象
     * @throws BusinessException 主密钥未配置、非 Base64 或解码后长度不是 32 字节时抛出
     */
    private SecretKeySpec getSecretKey() {
        if (encryptionKey == null || encryptionKey.isBlank()) {
            throw BusinessException.aiConfigError("未配置 AI_CONFIG_SECRET，无法加密保存 API 密钥");
        }
        // 主密钥必须是 Base64 编码且解码后为 32 字节（AES-256）
        final byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(encryptionKey.trim());
        } catch (IllegalArgumentException e) {
            throw BusinessException.aiConfigError("AI_CONFIG_SECRET 必须是 Base64 编码的 32 字节随机密钥");
        }
        if (keyBytes.length != AES_KEY_LENGTH) {
            throw BusinessException.aiConfigError("AI_CONFIG_SECRET 解码后必须为 32 字节");
        }
        return new SecretKeySpec(keyBytes, "AES");
    }
}

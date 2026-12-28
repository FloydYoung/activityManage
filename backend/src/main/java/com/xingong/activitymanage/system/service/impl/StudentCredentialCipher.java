package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 学生导入临时密码加密器（AES-256-GCM）。
 *
 * <p>密钥只从 {@code student.import.credential-key} 读取，该配置必须通过环境变量
 * {@code STUDENT_IMPORT_CREDENTIAL_KEY} 提供 Base64 编码的 32 字节密钥；代码和数据库
 * 中不保存固定默认密钥。未配置时导入确认直接失败，绝不降级为明文存储。</p>
 */
@Component
public class StudentCredentialCipher {

    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private final SecureRandom random = new SecureRandom();
    private final String encodedKey;

    public StudentCredentialCipher(
            @Value("${student.import.credential-key:}") String encodedKey) {
        this.encodedKey = encodedKey;
    }

    /** 确认导入前校验密钥已配置且格式正确，避免创建账号后才发现无法保存凭据。 */
    public void validateConfigured() {
        key();
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            throw new BusinessException("临时密码为空");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("临时密码加密失败");
        }
    }

    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            throw new BusinessException("临时密码凭据不存在");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(ciphertext);
            if (combined.length <= IV_LENGTH) {
                throw new BusinessException("临时密码凭据格式错误");
            }
            byte[] iv = new byte[IV_LENGTH];
            byte[] encrypted = new byte[combined.length - IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);
            System.arraycopy(combined, IV_LENGTH, encrypted, 0, encrypted.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("临时密码凭据解密失败");
        }
    }

    private SecretKeySpec key() {
        if (encodedKey == null || encodedKey.isBlank()) {
            throw new BusinessException(
                    "未配置学生导入凭据加密密钥，请设置环境变量 STUDENT_IMPORT_CREDENTIAL_KEY");
        }
        try {
            byte[] keyBytes = Base64.getDecoder().decode(encodedKey.trim());
            if (keyBytes.length != KEY_BYTES) {
                throw new BusinessException("学生导入凭据密钥必须为 Base64 编码的 32 字节");
            }
            return new SecretKeySpec(keyBytes, "AES");
        } catch (IllegalArgumentException e) {
            throw new BusinessException("学生导入凭据密钥不是合法的 Base64");
        }
    }
}

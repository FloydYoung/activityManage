package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StudentCredentialCipherTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void 临时密码加密后可解密且不保存明文() {
        StudentCredentialCipher cipher = new StudentCredentialCipher(KEY);
        String plaintext = "Temp#Pass123456";
        String encrypted = cipher.encrypt(plaintext);

        assertNotEquals(plaintext, encrypted);
        assertEquals(plaintext, cipher.decrypt(encrypted));
    }

    @Test
    void 未配置密钥或密钥错误时拒绝处理() {
        assertThrows(BusinessException.class,
                () -> new StudentCredentialCipher("").encrypt("x"));
        assertThrows(BusinessException.class,
                () -> new StudentCredentialCipher("not-base64").encrypt("x"));

        byte[] other = new byte[32];
        other[0] = 1;
        String otherKey = Base64.getEncoder().encodeToString(other);
        String encrypted = new StudentCredentialCipher(KEY).encrypt("secret");
        assertThrows(BusinessException.class,
                () -> new StudentCredentialCipher(otherKey).decrypt(encrypted));
    }
}

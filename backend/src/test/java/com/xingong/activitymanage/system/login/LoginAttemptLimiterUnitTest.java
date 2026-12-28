package com.xingong.activitymanage.system.login;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 登录限流组件的 Redis 故障降级、代理头信任和 Key 脱敏测试。
 */
class LoginAttemptLimiterUnitTest {

    @Test
    void Redis异常时登录检查fail_closed() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RuntimeException("redis down"));
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(redis, 5, 300, 300, 600, 300, "");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> limiter.beforeAttempt("alice", "10.0.0.1"));
        assertEquals(LoginAttemptLimiter.LOGIN_SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @Test
    void 成功登录后清理失败不影响已成功登录结果() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        doThrow(new RuntimeException("redis down")).when(redis).delete(anyString());
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(redis, 5, 300, 300, 600, 300, "");

        assertDoesNotThrow(() -> limiter.onLoginSuccess("alice"));
    }

    @Test
    void 未配置可信代理时忽略伪造的Forwarded头() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(redis, 5, 300, 300, 600, 300, "");

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "1.2.3.4, 5.6.7.8");
        assertEquals("10.0.0.1", limiter.resolveClientIp(request));
    }

    @Test
    void 仅可信代理才解析Forwarded头() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(
                redis, 5, 300, 300, 600, 300, "10.0.0.1");

        MockHttpServletRequest trusted = new MockHttpServletRequest();
        trusted.setRemoteAddr("10.0.0.1");
        trusted.addHeader("X-Forwarded-For", "1.2.3.4, 5.6.7.8");
        assertEquals("1.2.3.4", limiter.resolveClientIp(trusted));

        MockHttpServletRequest untrusted = new MockHttpServletRequest();
        untrusted.setRemoteAddr("10.0.0.2");
        untrusted.addHeader("X-Forwarded-For", "1.2.3.4");
        assertEquals("10.0.0.2", limiter.resolveClientIp(untrusted));
    }

    @Test
    void RedisKey使用哈希且命名空间明确() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(redis, 5, 300, 300, 600, 300, "");

        String accountKey = limiter.accountKey("Alice@Example");
        String ipKey = limiter.ipKey("2001:db8::1");
        assertTrue(accountKey.startsWith("auth:login:fail:"));
        assertTrue(ipKey.startsWith("auth:login:ip:"));
        assertFalse(accountKey.toLowerCase().contains("alice"));
        assertFalse(ipKey.contains("2001:db8"));
        assertEquals("::1", limiter.resolveClientIp(ipv6LoopbackRequest()));
    }

    private MockHttpServletRequest ipv6LoopbackRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        return request;
    }
}

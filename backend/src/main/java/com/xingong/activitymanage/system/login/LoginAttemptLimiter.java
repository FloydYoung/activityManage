package com.xingong.activitymanage.system.login;

import com.xingong.activitymanage.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 登录频率限制。
 *
 * <p>账号维度只统计密码错误次数；IP 维度统计所有登录请求。两者使用独立 Redis Key，
 * 计数通过 Lua 原子递增并在首次写入时设置过期时间，避免 GET 后 SET 的竞态。</p>
 *
 * <p>Redis 不可用时采用 fail-closed：返回统一“登录服务暂时不可用”，不继续校验密码，
 * 避免限流组件失效时被当作绕过通道。成功登录后清理账号失败计数，不清 IP 窗口计数。</p>
 */
@Component
public class LoginAttemptLimiter {

    public static final String TOO_MANY_ATTEMPTS = "登录尝试过于频繁，请稍后重试";
    public static final String LOGIN_SERVICE_UNAVAILABLE = "登录服务暂时不可用，请稍后重试";

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptLimiter.class);
    private static final String ACCOUNT_KEY_PREFIX = "auth:login:fail:";
    private static final String IP_KEY_PREFIX = "auth:login:ip:";

    private static final DefaultRedisScript<Long> RECORD_FAILURE_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "if c >= tonumber(ARGV[2]) then redis.call('EXPIRE', KEYS[1], ARGV[3]) end "
                    + "return c",
            Long.class);

    private static final DefaultRedisScript<Long> RECORD_IP_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final int accountMaxFailures;
    private final long accountFailureWindowSeconds;
    private final long accountCooldownSeconds;
    private final int ipMaxRequests;
    private final long ipWindowSeconds;
    private final Set<String> trustedProxies;

    public LoginAttemptLimiter(
            StringRedisTemplate redisTemplate,
            @Value("${auth.login.account.max-failures:5}") int accountMaxFailures,
            @Value("${auth.login.account.failure-window-seconds:300}") long accountFailureWindowSeconds,
            @Value("${auth.login.account.cooldown-seconds:300}") long accountCooldownSeconds,
            @Value("${auth.login.ip.max-requests:600}") int ipMaxRequests,
            @Value("${auth.login.ip.window-seconds:300}") long ipWindowSeconds,
            @Value("${auth.login.trusted-proxies:}") String trustedProxies) {
        this.redisTemplate = redisTemplate;
        this.accountMaxFailures = accountMaxFailures;
        this.accountFailureWindowSeconds = accountFailureWindowSeconds;
        this.accountCooldownSeconds = accountCooldownSeconds;
        this.ipMaxRequests = ipMaxRequests;
        this.ipWindowSeconds = ipWindowSeconds;
        this.trustedProxies = Arrays.stream(trustedProxies.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.toSet());
    }

    /**
     * 每次登录尝试前调用：账号是否处于失败冷却、IP 是否超过请求窗口。
     * IP 计数包含成功和失败请求，防止绕过账号限制刷请求。
     */
    public void beforeAttempt(String username, String clientIp) {
        String accountKey = accountKey(username);
        String ipKey = ipKey(clientIp);
        try {
            Long failures = parseLong(redisTemplate.opsForValue().get(accountKey));
            if (failures != null && failures >= accountMaxFailures) {
                throw new BusinessException(TOO_MANY_ATTEMPTS);
            }
            Long requests = redisTemplate.execute(RECORD_IP_SCRIPT, List.of(ipKey),
                    String.valueOf(ipWindowSeconds));
            if (requests != null && requests > ipMaxRequests) {
                throw new BusinessException(TOO_MANY_ATTEMPTS);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("登录限流 Redis 检查失败，按 fail-closed 拒绝登录请求: {}", e.getMessage());
            throw new BusinessException(LOGIN_SERVICE_UNAVAILABLE);
        }
    }

    /** 密码校验失败后记录账号和 IP 失败计数；IP 请求计数已在 beforeAttempt 中累加。 */
    public void onPasswordFailure(String username) {
        try {
            redisTemplate.execute(RECORD_FAILURE_SCRIPT, List.of(accountKey(username)),
                    String.valueOf(accountFailureWindowSeconds),
                    String.valueOf(accountMaxFailures),
                    String.valueOf(accountCooldownSeconds));
        } catch (RuntimeException e) {
            log.error("登录失败计数写入 Redis 失败，按 fail-closed 拒绝本次响应: {}", e.getMessage());
            throw new BusinessException(LOGIN_SERVICE_UNAVAILABLE);
        }
    }

    /** 成功登录清理账号失败计数；清理失败不回滚已签发登录态。 */
    public void onLoginSuccess(String username) {
        try {
            redisTemplate.delete(accountKey(username));
        } catch (RuntimeException e) {
            log.warn("登录成功后清理失败计数失败: {}", e.getMessage());
        }
    }

    /** 优先使用远端地址；只有远端地址属于显式可信代理时才解析 X-Forwarded-For。 */
    public String resolveClientIp(HttpServletRequest request) {
        String remote = normalizeIp(request.getRemoteAddr());
        if (remote.isEmpty()) {
            remote = "unknown";
        }
        if (!trustedProxies.contains(remote)) {
            return remote;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.trim().isEmpty()) {
            return remote;
        }
        // 可信代理场景取最左侧客户端地址；第一个非法/空值则回退远端地址。
        for (String part : forwarded.split(",")) {
            String candidate = normalizeIp(part);
            if (!candidate.isEmpty()) {
                return candidate;
            }
        }
        return remote;
    }

    /** 测试和运维诊断使用，不暴露到接口响应。 */
    public String accountKey(String username) {
        return ACCOUNT_KEY_PREFIX + digest(normalizeUsername(username));
    }

    public String ipKey(String clientIp) {
        return IP_KEY_PREFIX + digest(normalizeIp(clientIp));
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeIp(String ip) {
        if (ip == null) {
            return "";
        }
        String value = ip.trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if ("0:0:0:0:0:0:0:1".equals(value)) {
            return "::1";
        }
        if (value.toLowerCase(Locale.ROOT).startsWith("::ffff:")) {
            return value.substring("::ffff:".length());
        }
        return value;
    }

    private String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private Long parseLong(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

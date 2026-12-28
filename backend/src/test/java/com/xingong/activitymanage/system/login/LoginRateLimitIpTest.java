package com.xingong.activitymanage.system.login;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.framework.redis.RedisCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * IP 维度登录请求限流测试：区分账号失败计数，验证不同 IP 隔离和窗口恢复。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "auth.login.account.max-failures=100",
        "auth.login.account.failure-window-seconds=60",
        "auth.login.account.cooldown-seconds=60",
        "auth.login.ip.max-requests=3",
        "auth.login.ip.window-seconds=2"
})
class LoginRateLimitIpTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String PASSWORD = "RateLimitPass123";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private LoginAttemptLimiter limiter;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private RedisCache redisCache;

    private Long userId;
    private String username;
    private final List<String> ips = new ArrayList<>();

    @BeforeEach
    void setUp() {
        int s = SEQ.incrementAndGet();
        username = "qa_lrip_" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username,password,real_name,status,must_change_password) "
                        + "VALUES(?,?,?,1,0)",
                username, passwordEncoder.encode(PASSWORD), "QA IP限流用户" + s);
        userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", userId, roleId);
    }

    @AfterEach
    void cleanup() {
        redisTemplate.delete(limiter.accountKey(username));
        for (String ip : ips) {
            redisTemplate.delete(limiter.ipKey(ip));
        }
        redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + userId + ":*");
        jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
    }

    private JsonNode call(String path, String username, String password, String ip) throws Exception {
        ips.add(ip);
        MvcResult result = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", password)))
                        .with(request -> {
                            request.setRemoteAddr(ip);
                            return request;
                        }))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void 正常登录不受影响() throws Exception {
        assertEquals(200, call("/api/auth/login", username, PASSWORD, "10.30.0.1")
                .path("code").asInt());
    }

    @Test
    void 同一IP超过阈值被限制_窗口到期恢复() throws Exception {
        String ip = "10.30.0.2";
        for (int i = 1; i <= 3; i++) {
            assertEquals(600, call("/api/auth/login", username, "wrong-" + i, ip)
                    .path("code").asInt());
        }
        JsonNode blocked = call("/api/auth/login", username, PASSWORD, ip);
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"), blocked.toString());

        Thread.sleep(2200);
        assertEquals(200, call("/api/auth/login", username, PASSWORD, ip)
                .path("code").asInt());
    }

    @Test
    void 不同IP之间不共享IP窗口() throws Exception {
        for (int i = 1; i <= 3; i++) {
            assertEquals(600, call("/api/auth/login", username, "wrong-" + i, "10.30.0.3")
                    .path("code").asInt());
        }
        assertEquals(200, call("/api/auth/login", username, PASSWORD, "10.30.0.4")
                .path("code").asInt());
    }

    @Test
    void 小程序登录高频请求受IP限制_到期恢复() throws Exception {
        String ip = "10.30.0.5";
        for (int i = 1; i <= 3; i++) {
            assertEquals(600, call("/api/auth/mini-login", username, "wrong-" + i, ip)
                    .path("code").asInt());
        }
        JsonNode blocked = call("/api/auth/mini-login", username, PASSWORD, ip);
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"), blocked.toString());

        Thread.sleep(2200);
        assertEquals(200, call("/api/auth/mini-login", username, PASSWORD, ip)
                .path("code").asInt());
    }
}

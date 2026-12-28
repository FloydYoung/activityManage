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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 账号级登录限流测试：账号失败计数、冷却、成功清理、并发原子计数、mini-login。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "auth.login.account.max-failures=3",
        "auth.login.account.failure-window-seconds=2",
        "auth.login.account.cooldown-seconds=1",
        "auth.login.ip.max-requests=1000",
        "auth.login.ip.window-seconds=60"
})
class LoginRateLimitAccountTest {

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

    private final List<Long> userIds = new ArrayList<>();
    private final List<String> usernames = new ArrayList<>();
    private final List<String> ips = new CopyOnWriteArrayList<>();

    private String createUser(String roleCode) {
        int s = SEQ.incrementAndGet();
        String username = "qa_lr_" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username,password,real_name,status,must_change_password) "
                        + "VALUES(?,?,?,1,0)",
                username, passwordEncoder.encode(PASSWORD), "QA 限流用户" + s);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code=?", Long.class, roleCode);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", uid, roleId);
        userIds.add(uid);
        usernames.add(username);
        return username;
    }

    private JsonNode login(String username, String password, String ip) throws Exception {
        ips.add(ip);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("username", username, "password", password)))
                        .with(request -> {
                            request.setRemoteAddr(ip);
                            return request;
                        }))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void expectCode(JsonNode response, int code) {
        assertEquals(code, response.path("code").asInt(), response.toString());
    }

    @BeforeEach
    void setUp() {
        userIds.clear();
        usernames.clear();
        ips.clear();
    }

    @AfterEach
    void cleanup() {
        for (String username : usernames) {
            redisTemplate.delete(limiter.accountKey(username));
        }
        for (String ip : ips) {
            redisTemplate.delete(limiter.ipKey(ip));
        }
        for (Long userId : userIds) {
            redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + userId + ":*");
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
    }

    @Test
    void 正常登录不受影响() throws Exception {
        String username = createUser("STUDENT");
        expectCode(login(username, PASSWORD, "10.20.0.1"), 200);
        assertEquals(null, redisTemplate.opsForValue().get(limiter.accountKey(username)));
    }

    @Test
    void 少量失败后成功登录并清除失败计数() throws Exception {
        String username = createUser("STUDENT");
        expectCode(login(username, "wrong-1", "10.20.0.2"), 600);
        expectCode(login(username, "wrong-2", "10.20.0.2"), 600);
        expectCode(login(username, PASSWORD, "10.20.0.2"), 200);
        assertEquals(null, redisTemplate.opsForValue().get(limiter.accountKey(username)));
    }

    @Test
    void 达到阈值后冷却期间正确密码也不能绕过_到期恢复() throws Exception {
        String username = createUser("STUDENT");
        for (int i = 1; i <= 3; i++) {
            expectCode(login(username, "wrong-" + i, "10.20.0.3"), 600);
        }
        JsonNode blocked = login(username, PASSWORD, "10.20.0.4");
        expectCode(blocked, 600);
        assertTrue(blocked.path("message").asText().contains("频繁"), blocked.toString());

        Thread.sleep(1200);
        expectCode(login(username, PASSWORD, "10.20.0.5"), 200);
    }

    @Test
    void 不存在的账号也受限且不泄露账号存在性() throws Exception {
        String username = "qa_lr_missing_" + SEQ.incrementAndGet();
        usernames.add(username);
        for (int i = 1; i <= 3; i++) {
            expectCode(login(username, "wrong-" + i, "10.20.0.6"), 600);
        }
        JsonNode blocked = login(username, "wrong-again", "10.20.0.7");
        expectCode(blocked, 600);
        assertTrue(blocked.path("message").asText().contains("频繁"));
    }

    @Test
    void 不同账号的失败计数相互独立() throws Exception {
        String a = createUser("STUDENT");
        String b = createUser("STUDENT");
        for (int i = 1; i <= 3; i++) {
            expectCode(login(a, "wrong-" + i, "10.20.0.8"), 600);
        }
        expectCode(login(a, PASSWORD, "10.20.0.8"), 600);
        expectCode(login(b, PASSWORD, "10.20.0.8"), 200);
    }

    @Test
    void 并发失败请求不能突破限流() throws Exception {
        String username = createUser("STUDENT");
        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            final int n = i;
            executor.submit(() -> {
                try {
                    start.await();
                    login(username, "wrong-" + n, "10.20.0.9");
                } catch (Exception ignored) {
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        executor.shutdown();
        JsonNode blocked = login(username, PASSWORD, "10.20.0.9");
        expectCode(blocked, 600);
        assertTrue(blocked.path("message").asText().contains("频繁"));
    }

    @Test
    void 小程序登录同样受限_到期恢复() throws Exception {
        String username = createUser("STUDENT");
        for (int i = 1; i <= 3; i++) {
            MvcResult result = mockMvc.perform(post("/api/auth/mini-login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    java.util.Map.of("username", username, "password", "wrong-" + i)))
                            .with(request -> {
                                request.setRemoteAddr("10.20.1.1");
                                return request;
                            }))
                    .andReturn();
            ips.add("10.20.1.1");
            expectCode(objectMapper.readTree(
                    result.getResponse().getContentAsString(StandardCharsets.UTF_8)), 600);
        }
        MvcResult blockedResult = mockMvc.perform(post("/api/auth/mini-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("username", username, "password", PASSWORD)))
                        .with(request -> {
                            request.setRemoteAddr("10.20.1.2");
                            return request;
                        }))
                .andReturn();
        ips.add("10.20.1.2");
        JsonNode blocked = objectMapper.readTree(
                blockedResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        expectCode(blocked, 600);
        assertTrue(blocked.path("message").asText().contains("频繁"));

        Thread.sleep(1200);
        MvcResult recovered = mockMvc.perform(post("/api/auth/mini-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("username", username, "password", PASSWORD)))
                        .with(request -> {
                            request.setRemoteAddr("10.20.1.3");
                            return request;
                        }))
                .andReturn();
        ips.add("10.20.1.3");
        expectCode(objectMapper.readTree(
                recovered.getResponse().getContentAsString(StandardCharsets.UTF_8)), 200);
    }
}

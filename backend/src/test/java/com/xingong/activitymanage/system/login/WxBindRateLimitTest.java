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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * wx-bind 登录限流旁路修复测试。
 *
 * <p>覆盖账号/IP 限流复用、跨接口共享计数、绑定冲突不计密码失败、IP 窗口、
 * 并发失败和 Redis 降级（降级由 LoginAttemptLimiterUnitTest 覆盖）。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "auth.login.account.max-failures=3",
        "auth.login.account.failure-window-seconds=2",
        "auth.login.account.cooldown-seconds=1",
        "auth.login.ip.max-requests=5",
        "auth.login.ip.window-seconds=2"
})
class WxBindRateLimitTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String PASSWORD = "WxBindRate123";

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

    private Long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "qa_wxbind_" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username,password,real_name,status,must_change_password) "
                        + "VALUES(?,?,?,1,0)",
                username, passwordEncoder.encode(PASSWORD), "QA wx-bind限流" + s);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", uid, roleId);
        userIds.add(uid);
        usernames.add(username);
        return uid;
    }

    private String usernameOf(Long uid) {
        return jdbcTemplate.queryForObject("SELECT username FROM sys_user WHERE id=?", String.class, uid);
    }

    private int bindingCount(Long uid) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user_wechat WHERE user_id=?", Integer.class, uid);
    }

    private JsonNode call(String path, Map<String, Object> body, String ip) throws Exception {
        ips.add(ip);
        MvcResult result = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body))
                        .with(request -> {
                            request.setRemoteAddr(ip);
                            return request;
                        }))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode bind(String username, String password, String code, String ip) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        body.put("code", code);
        return call("/api/auth/wx-bind", body, ip);
    }

    @BeforeEach
    void setUp() {
        userIds.clear();
        usernames.clear();
        ips.clear();
    }

    @AfterEach
    void cleanup() {
        for (Long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user_wechat WHERE user_id=?", uid);
        }
        for (String username : usernames) {
            redisTemplate.delete(limiter.accountKey(username));
        }
        for (String ip : ips) {
            redisTemplate.delete(limiter.ipKey(ip));
        }
        for (Long uid : userIds) {
            redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + uid + ":*");
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
    }

    private String code(String suffix) {
        return "qa-wxbind-" + SEQ.incrementAndGet() + "-" + suffix;
    }

    @Test
    void 正常密码认证及绑定成功() throws Exception {
        Long uid = createUser();
        JsonNode response = bind(usernameOf(uid), PASSWORD, code("ok"), "10.40.0.1");
        assertEquals(200, response.path("code").asInt(), response.toString());
        assertEquals(1, bindingCount(uid));
    }

    @Test
    void 少量密码错误后仍可正常绑定且密码错误不落绑定() throws Exception {
        Long uid = createUser();
        String username = usernameOf(uid);
        assertEquals(600, bind(username, "wrong-1", code("bad1"), "10.40.0.2").path("code").asInt());
        assertEquals(0, bindingCount(uid));
        assertEquals(600, bind(username, "wrong-2", code("bad2"), "10.40.0.3").path("code").asInt());
        assertEquals(0, bindingCount(uid));
        JsonNode ok = bind(username, PASSWORD, code("ok"), "10.40.0.4");
        assertEquals(200, ok.path("code").asInt(), ok.toString());
        assertEquals(1, bindingCount(uid));
        assertEquals(null, redisTemplate.opsForValue().get(limiter.accountKey(username)));
    }

    @Test
    void 达到阈值后正确密码不能绕过并到期恢复() throws Exception {
        Long uid = createUser();
        String username = usernameOf(uid);
        for (int i = 1; i <= 3; i++) {
            assertEquals(600, bind(username, "wrong-" + i, code("bad" + i), "10.40.1." + i)
                    .path("code").asInt());
        }
        JsonNode blocked = bind(username, PASSWORD, code("blocked"), "10.40.1.10");
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"));
        assertEquals(0, bindingCount(uid), "冷却期间不能建立绑定");

        Thread.sleep(1200);
        JsonNode recovered = bind(username, PASSWORD, code("recovered"), "10.40.1.11");
        assertEquals(200, recovered.path("code").asInt(), recovered.toString());
        assertEquals(1, bindingCount(uid));
    }

    @Test
    void wxBind与登录接口共享账号失败计数() throws Exception {
        Long uid = createUser();
        String username = usernameOf(uid);
        bind(username, "wrong-1", code("share1"), "10.40.2.1");
        bind(username, "wrong-2", code("share2"), "10.40.2.2");
        Map<String, Object> login = Map.of("username", username, "password", "wrong-3");
        assertEquals(600, call("/api/auth/login", login, "10.40.2.3").path("code").asInt());

        JsonNode blocked = bind(username, PASSWORD, code("share-blocked"), "10.40.2.4");
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"));
        assertEquals(0, bindingCount(uid));
    }

    @Test
    void wxBind与小程序登录共享账号失败计数() throws Exception {
        Long uid = createUser();
        String username = usernameOf(uid);
        bind(username, "wrong-1", code("m1"), "10.40.3.1");
        bind(username, "wrong-2", code("m2"), "10.40.3.2");
        Map<String, Object> mini = Map.of("username", username, "password", "wrong-3");
        assertEquals(600, call("/api/auth/mini-login", mini, "10.40.3.3").path("code").asInt());

        JsonNode blocked = bind(username, PASSWORD, code("m-blocked"), "10.40.3.4");
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"));
    }

    @Test
    void 绑定冲突不会被误记为密码错误() throws Exception {
        Long first = createUser();
        Long second = createUser();
        String firstUsername = usernameOf(first);
        String secondUsername = usernameOf(second);
        String sharedCode = code("shared");
        assertEquals(200, bind(firstUsername, PASSWORD, sharedCode, "10.40.4.1").path("code").asInt());

        JsonNode conflict = bind(secondUsername, PASSWORD, sharedCode, "10.40.4.2");
        assertEquals(600, conflict.path("code").asInt(), conflict.toString());
        assertTrue(conflict.path("message").asText().contains("已绑定"));
        assertEquals(0, bindingCount(second));

        bind(secondUsername, "wrong-a", code("c1"), "10.40.4.3");
        bind(secondUsername, "wrong-b", code("c2"), "10.40.4.4");
        Map<String, Object> login = Map.of("username", secondUsername, "password", PASSWORD);
        assertEquals(200, call("/api/auth/login", login, "10.40.4.5").path("code").asInt(),
                "绑定冲突不能计入密码失败次数");
    }

    @Test
    void IP窗口覆盖wxBind并可恢复() throws Exception {
        // 同一 IP 用 5 个不同不存在账号失败，填满 IP 窗口；每个账号只失败一次。
        for (int i = 1; i <= 5; i++) {
            String username = "qa_wxbind_missing_" + SEQ.incrementAndGet();
            usernames.add(username);
            assertEquals(600, bind(username, "wrong", code("ip" + i), "10.40.5.1")
                    .path("code").asInt());
        }
        Long uid = createUser();
        JsonNode blocked = bind(usernameOf(uid), PASSWORD, code("ip-blocked"), "10.40.5.1");
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"));
        assertEquals(0, bindingCount(uid));

        Thread.sleep(2200);
        JsonNode recovered = bind(usernameOf(uid), PASSWORD, code("ip-ok"), "10.40.5.1");
        assertEquals(200, recovered.path("code").asInt(), recovered.toString());
        assertEquals(1, bindingCount(uid));
    }

    @Test
    void 并发密码错误不会突破账号计数() throws Exception {
        Long uid = createUser();
        String username = usernameOf(uid);
        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            final int n = i;
            executor.submit(() -> {
                try {
                    start.await();
                    bind(username, "wrong-" + n, code("con" + n), "10.40.6." + (n + 1));
                } catch (Exception ignored) {
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        executor.shutdown();

        JsonNode blocked = bind(username, PASSWORD, code("con-blocked"), "10.40.6.20");
        assertEquals(600, blocked.path("code").asInt(), blocked.toString());
        assertTrue(blocked.path("message").asText().contains("频繁"));
    }
}

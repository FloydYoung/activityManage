package com.xingong.activitymanage.schedule.web;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.GlobalExceptionHandler;
import com.xingong.activitymanage.framework.redis.RedisCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 真实 HTTP multipart 超限验证。
 *
 * <p>使用随机端口的真实 Tomcat，将 multipart 上限调为 1KB，上传 4KB 文件，
 * 确认请求在进入业务方法前被容器拒绝，并由全局异常处理器返回明确提示。
 * 通过日志区分是「全局处理器」还是「服务层二次校验」处理的。</p>
 *
 * <p>数据库仅写隔离测试库 activity_manage_test；登录态写 Redis 后在本类内清理。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.servlet.multipart.max-file-size=1KB",
        "spring.servlet.multipart.max-request-size=1KB",
        "file.upload-dir=target/p-multipart-limit"
})
class MultipartLimitIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String ISOLATED_DB = "activity_manage_test";
    private static final String PASSWORD = "Multipart#Test1";

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RedisCache redisCache;

    private Long userId;
    private String username;
    private Long studentRoleId;

    @BeforeEach
    void setUp() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        Assumptions.assumeTrue(ISOLATED_DB.equals(database),
                "写库测试仅在 " + ISOLATED_DB + " 上运行，当前数据库为：" + database);

        username = "pmulti" + SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, passwordEncoder.encode(PASSWORD), "multipart 超限测试用户");
        userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        studentRoleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", userId, studentRoleId);
    }

    @AfterEach
    void tearDown() {
        if (userId != null) {
            redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + userId + ":*");
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
    }

    @Test
    void 真实HTTP超限由容器触发并返回明确大小提示() throws Exception {
        String token = login();

        Logger handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        handlerLogger.addAppender(appender);
        ResponseEntity<String> response;
        try {
            byte[] content = ("<html><body>" + "x".repeat(4096) + "</body></html>")
                    .getBytes(StandardCharsets.UTF_8);
            MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            form.add("file", new ByteArrayResource(content) {
                @Override
                public String getFilename() {
                    return "课表.xls";
                }
            });
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            headers.setBearerAuth(token);
            response = restTemplate.postForEntity(
                    "/api/student/schedule/import", new HttpEntity<>(form, headers), String.class);
        } finally {
            handlerLogger.detachAppender(appender);
        }

        assertEquals(200, response.getStatusCode().value(), "项目约定业务错误 HTTP 仍为 200");
        JsonNode body = objectMapper.readTree(response.getBody());
        assertEquals(600, body.path("code").asInt());
        assertEquals("文件大小不能超过1KB", body.path("message").asText());

        List<String> logs = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertTrue(logs.stream().anyMatch(m -> m.startsWith("上传文件超过大小限制")),
                "应由全局异常处理器处理，实际日志：" + logs);
        assertFalse(logs.stream().anyMatch(m -> m.startsWith("业务异常: 文件大小不能超过")),
                "不应走到服务层二次校验，实际日志：" + logs);
    }

    @Test
    void 其他multipart解析错误不误报为文件过大() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MultipartProbeController())
                .setControllerAdvice(new GlobalExceptionHandler("10MB"))
                .build();

        mockMvc.perform(post("/__probe/multipart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("文件上传请求格式错误"));

        mockMvc.perform(post("/__probe/size"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(600))
                .andExpect(jsonPath("$.message").value("文件大小不能超过10MB"));
    }

    private String login() throws Exception {
        ResponseEntity<String> resp = restTemplate.postForEntity("/api/auth/login",
                Map.of("username", username, "password", PASSWORD), String.class);
        assertEquals(200, resp.getStatusCode().value());
        JsonNode body = objectMapper.readTree(resp.getBody());
        assertEquals(200, body.path("code").asInt());
        String token = body.path("data").path("token").asText();
        assertFalse(token.isEmpty(), "登录应返回 token");
        return token;
    }

    /** 仅用于让 MockMvc 走真实异常解析链路的探针控制器 */
    @RestController
    static class MultipartProbeController {

        @PostMapping("/__probe/multipart")
        public void malformed() {
            throw new MultipartException("malformed multipart body");
        }

        @PostMapping("/__probe/size")
        public void tooLarge() {
            throw new MaxUploadSizeExceededException(1024);
        }
    }
}

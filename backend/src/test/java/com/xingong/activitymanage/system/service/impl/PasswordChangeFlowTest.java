package com.xingong.activitymanage.system.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 首次登录强制改密与 JWT 过滤器拦截的真实 HTTP 测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordChangeFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private RedisCache redisCache;

    private Long userId;

    @AfterEach
    void cleanup() {
        if (userId != null) {
            authService.clearPasswordChangeRequired(userId);
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
            userId = null;
        }
    }

    @Test
    void 首次登录改密前被拦截改密后可正常访问() throws Exception {
        String username = "pwd_flow_" + (System.currentTimeMillis() % 1_000_000);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        UserCreateDTO create = new UserCreateDTO();
        create.setUsername(username);
        create.setPassword("TempPass123");
        create.setRealName("首次改密测试");
        create.setRoleIds(List.of(roleId));
        userId = userService.create(create);
        authService.markPasswordChangeRequired(userId);
        // 模拟 Redis 丢失：数据库标记仍然生效
        redisCache.deleteObject(Constants.PASSWORD_CHANGE_REQUIRED_KEY + userId);
        assertEquals(true, authService.isPasswordChangeRequired(userId));

        String loginBody = objectMapper.writeValueAsString(
                new LoginRequest(username, "TempPass123"));
        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode loginRoot = objectMapper.readTree(loginJson);
        assertEquals(200, loginRoot.path("code").asInt());
        assertEquals(true, loginRoot.path("data").path("mustChangePassword").asBoolean());
        String token = loginRoot.path("data").path("token").asText();

        String blockedJson = mockMvc.perform(get("/api/notice/page")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode blocked = objectMapper.readTree(blockedJson);
        assertEquals(403, blocked.path("code").asInt());
        assertEquals("请先修改初始密码", blocked.path("message").asText());

        String changeBody = objectMapper.writeValueAsString(
                new PasswordRequest("TempPass123", "NewPass456"));
        String changedJson = mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changeBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode changed = objectMapper.readTree(changedJson);
        assertEquals(200, changed.path("code").asInt());
        String newToken = changed.path("data").path("token").asText();
        assertFalse(authService.isPasswordChangeRequired(newToken));

        String okJson = mockMvc.perform(get("/api/notice/page")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(200, objectMapper.readTree(okJson).path("code").asInt());
    }

    private record LoginRequest(String username, String password) {
    }

    private record PasswordRequest(String oldPassword, String newPassword) {
    }
}

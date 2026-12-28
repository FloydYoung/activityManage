package com.xingong.activitymanage.ai.controller;

import com.xingong.activitymanage.ai.service.AiServiceClient;
import com.xingong.activitymanage.ai.vo.AiActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanResultVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.redis.RedisCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 活动策划助手 HTTP 权限链路：JWT 过滤器 -> Security -> @RequiresRole。
 *
 * <p>使用测试签发的登录态，不修改任何现有账号密码；覆盖 ADMIN、ACTIVITY_OWNER、
 * STUDENT 与未登录四种身份，并确认活动负责人不会因此获得其他管理员接口。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class AiPlannerHttpAccessTest {

    private static final AtomicLong SEQ = new AtomicLong(990_000_000L);

    private static final String VALID_PLAN_BODY = """
            {
              "topic": "大学生网络安全宣传",
              "activityType": "学术讲座",
              "goal": "提升网络安全意识",
              "targetAudience": "大一大二学生",
              "expectedParticipants": 100,
              "schedule": "11月28日下午",
              "location": "8号楼报告厅"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private RedisCache redisCache;

    @MockBean
    private AiServiceClient aiServiceClient;

    private final List<Long> syntheticUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(aiServiceClient.generateActivityPlan(any())).thenReturn(new AiActivityPlanResultVO());
        when(aiServiceClient.generateActivityInterestTags(any()))
                .thenReturn(new AiActivityInterestTagResultVO());
    }

    @AfterEach
    void cleanup() {
        for (Long userId : syntheticUserIds) {
            redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + userId + ":*");
        }
        syntheticUserIds.clear();
        SecurityContextHolder.clearContext();
    }

    private String tokenFor(String... roles) {
        long userId = SEQ.incrementAndGet();
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p20ai" + userId);
        loginUser.setRoles(List.of(roles));

        String token = jwtUtils.createToken(loginUser);
        String key = Constants.LOGIN_TOKEN_KEY + userId + ":" + jwtUtils.getUuid(token);
        redisCache.setObject(key, loginUser, 5, TimeUnit.MINUTES);
        syntheticUserIds.add(userId);
        return token;
    }

    private void expectPlanAllowed(String token) throws Exception {
        mockMvc.perform(post("/api/ai/activity-plan")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PLAN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void 管理员与活动负责人可调用AI策划() throws Exception {
        expectPlanAllowed(tokenFor(Constants.ROLE_ADMIN));
        expectPlanAllowed(tokenFor(Constants.ROLE_ACTIVITY_OWNER));
        verify(aiServiceClient, org.mockito.Mockito.times(2)).generateActivityPlan(any());
    }

    @Test
    void 学生调用AI策划返回403且不触达AI服务() throws Exception {
        mockMvc.perform(post("/api/ai/activity-plan")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PLAN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        verify(aiServiceClient, never()).generateActivityPlan(any());
    }

    @Test
    void 未登录调用AI策划返回401且不触达AI服务() throws Exception {
        mockMvc.perform(post("/api/ai/activity-plan")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PLAN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
        verify(aiServiceClient, never()).generateActivityPlan(any());
    }

    @Test
    void 活动兴趣标签接口_管理员与负责人可用_学生和未登录拒绝() throws Exception {
        String body = "{\"activityName\":\"校园编程马拉松\",\"keywords\":\"编程、人工智能\"}";
        mockMvc.perform(post("/api/ai/activity-interest-tags")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post("/api/ai/activity-interest-tags")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_ACTIVITY_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post("/api/ai/activity-interest-tags")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(post("/api/ai/activity-interest-tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
        verify(aiServiceClient, org.mockito.Mockito.times(2)).generateActivityInterestTags(any());
    }

    @Test
    void 活动负责人不能调用AI连通性测试接口() throws Exception {
        mockMvc.perform(post("/api/ai/test-generation")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_ACTIVITY_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void 活动负责人不能获得系统用户管理权限() throws Exception {
        mockMvc.perform(get("/api/system/user/page")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_ACTIVITY_OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void 活动负责人原有活动查询权限不受影响() throws Exception {
        mockMvc.perform(get("/api/activity/tag/list")
                        .header(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + tokenFor(Constants.ROLE_ACTIVITY_OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }
}

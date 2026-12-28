package com.xingong.activitymanage.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.xingong.activitymanage.ai.config.AiServiceProperties;
import com.xingong.activitymanage.ai.dto.AiActivityFeedbackRequest;
import com.xingong.activitymanage.ai.dto.AiActivityPlanRequest;
import com.xingong.activitymanage.ai.dto.AiFeedbackRatingDistribution;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanResultVO;
import com.xingong.activitymanage.ai.vo.AiStructuredResultVO;
import com.xingong.activitymanage.ai.vo.AiTextResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spring Boot AI 网关客户端 Mock 测试。使用 JDK 内置 HttpServer，不访问真实 AI 服务。
 */
class AiServiceClientTest {

    private HttpServer server;
    private ExecutorService executor;
    private AiServiceProperties properties;
    private AiServiceClient client;
    private final AtomicReference<String> lastToken = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        properties = new AiServiceProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setServiceToken("test-service-token");
        properties.setConnectTimeoutMs(1000);
        properties.setReadTimeoutMs(1000);
        client = new AiServiceClient(properties, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastToken.set(exchange.getRequestHeaders().getFirst("X-AI-Service-Token"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            try {
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            } finally {
                exchange.close();
            }
        });
        server.start();
    }

    @Test
    void 普通文本生成解析成功并携带服务间Token() throws Exception {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"content\":\"测试回复\",\"duration_ms\":12}";
        respond("/api/v1/ai/test-generation", 200, body);

        AiTextResultVO result = client.generateText("你好");

        assertEquals("qwen3.8-max", result.getModel());
        assertEquals("测试回复", result.getContent());
        assertEquals(12, result.getDurationMs());
        assertEquals("/api/v1/ai/test-generation", lastPath.get());
        assertEquals("test-service-token", lastToken.get());
    }

    @Test
    void 结构化生成解析成功() throws Exception {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":25,"
                + "\"content\":{\"activity_name\":\"网络安全宣传\","
                + "\"activity_goal\":\"提高安全意识\","
                + "\"activity_description\":\"校园活动\","
                + "\"activity_process\":[\"开场\",\"讲座\"]}}";
        respond("/api/v1/ai/test-structured-generation", 200, body);

        AiStructuredResultVO result = client.generateStructured("网络安全");

        assertEquals("qwen3.8-max", result.getModel());
        assertEquals("网络安全宣传", result.getContent().getActivityName());
        assertEquals(2, result.getContent().getActivityProcess().size());
        assertEquals(25, result.getDurationMs());
    }

    @Test
    void 活动策划结构化结果解析成功() {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":33,"
                + "\"content\":{"
                + "\"activity_name\":\"网络安全宣传\","
                + "\"background_and_purpose\":\"背景\","
                + "\"activity_description\":\"简介\","
                + "\"target_audience\":\"学生\","
                + "\"time_and_location\":{\"time\":\"11月\",\"location\":\"报告厅\"},"
                + "\"activity_process\":[{\"stage\":\"开场\",\"time\":\"10:00\",\"content\":\"介绍\"}],"
                + "\"staffing\":[{\"role\":\"主持\",\"responsibility\":\"控场\"}],"
                + "\"materials\":[{\"item\":\"横幅\",\"quantity\":\"1\",\"note\":\"\"}],"
                + "\"budget_suggestions\":[{\"item\":\"物料\",\"quantity\":\"1批\",\"amount\":200.50,\"note\":\"\"}],"
                + "\"promotion_plan\":\"宣传\","
                + "\"risk_and_emergency_plan\":\"预案\","
                + "\"evaluation_method\":\"问卷\"}}";
        respond("/api/v1/ai/activity-plan", 200, body);
        AiActivityPlanRequest request = new AiActivityPlanRequest();
        request.setTopic("网络安全");
        request.setActivityType("学术讲座");
        request.setGoal("提高意识");
        request.setTargetAudience("学生");
        request.setExpectedParticipants(100);
        request.setSchedule("11月");
        request.setLocation("报告厅");
        request.setBudget("1000");
        request.setAdditionalRequirements("无");
        AiActivityPlanResultVO result = client.generateActivityPlan(request);
        assertEquals("qwen3.8-max", result.getModel());
        assertEquals("网络安全宣传", result.getContent().getActivityName());
        assertEquals("报告厅", result.getContent().getTimeAndLocation().getLocation());
        assertEquals(1, result.getContent().getActivityProcess().size());
        assertEquals(1, result.getContent().getBudgetSuggestions().size());
        assertEquals("1批", result.getContent().getBudgetSuggestions().get(0).getQuantity());
        assertEquals(0, new java.math.BigDecimal("200.50")
                .compareTo(result.getContent().getBudgetSuggestions().get(0).getAmount()));
        assertEquals(33, result.getDurationMs());
    }

    @Test
    void 非法预算金额字符串被拒绝() {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":1,"
                + "\"content\":{"
                + "\"activity_name\":\"活动\",\"background_and_purpose\":\"背景\","
                + "\"activity_description\":\"简介\",\"target_audience\":\"学生\","
                + "\"time_and_location\":{\"time\":\"时间\",\"location\":\"地点\"},"
                + "\"activity_process\":[],\"staffing\":[],\"materials\":[],"
                + "\"budget_suggestions\":[{\"item\":\"场地\",\"amount\":\"}]}],\",\"note\":\"\"}],"
                + "\"promotion_plan\":\"宣传\",\"risk_and_emergency_plan\":\"预案\","
                + "\"evaluation_method\":\"问卷\"}}";
        respond("/api/v1/ai/activity-plan", 200, body);
        AiActivityPlanRequest request = new AiActivityPlanRequest();
        request.setTopic("网络安全");
        request.setActivityType("学术讲座");
        request.setGoal("提高意识");
        request.setTargetAudience("学生");
        request.setExpectedParticipants(100);
        request.setSchedule("11月");
        request.setLocation("报告厅");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.generateActivityPlan(request));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void 上游401返回认证失败提示() {
        respond("/api/v1/ai/test-generation", 401, "{\"success\":false}");
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("认证失败"));
    }

    @Test
    void 上游500返回统一不可用提示() {
        respond("/api/v1/ai/test-generation", 500, "{\"success\":false}");
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("暂时不可用"));
    }

    @Test
    void 非JSON响应返回格式异常() {
        respond("/api/v1/ai/test-generation", 200, "not json");
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void 空响应体返回格式异常() {
        respond("/api/v1/ai/test-generation", 200, "");
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void 成功标记为false时返回调用失败() {
        respond("/api/v1/ai/test-generation", 200, "{\"success\":false,\"model\":\"qwen3.8-max\"}");
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("调用失败"));
    }

    @Test
    void 连接失败返回统一不可用提示() {
        properties.setBaseUrl("http://127.0.0.1:1");
        client = new AiServiceClient(properties, new ObjectMapper());
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("暂时不可用"));
    }

    @Test
    void 读取超时返回超时提示() {
        properties.setReadTimeoutMs(200);
        client = new AiServiceClient(properties, new ObjectMapper());
        server.createContext("/api/v1/ai/test-generation", exchange -> {
            try {
                Thread.sleep(800);
                byte[] bytes = "{\"success\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            } catch (Exception ignored) {
                // 客户端超时后连接可能已关闭，测试只关心客户端异常类型
            } finally {
                exchange.close();
            }
        });
        server.start();

        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("超时"));
    }

    private AiActivityFeedbackRequest feedbackRequest() {
        AiActivityFeedbackRequest request = new AiActivityFeedbackRequest();
        request.setActivityName("网络安全宣传");
        request.setActivityType("学术讲座");
        request.setTotalEvaluations(3);
        request.setAverageRating(new java.math.BigDecimal("4.0"));
        request.setTextEvaluationCount(2);
        request.setRatingDistribution(java.util.List.of(
                new AiFeedbackRatingDistribution(1, 0, new java.math.BigDecimal("0.0")),
                new AiFeedbackRatingDistribution(2, 0, new java.math.BigDecimal("0.0")),
                new AiFeedbackRatingDistribution(3, 1, new java.math.BigDecimal("33.3")),
                new AiFeedbackRatingDistribution(4, 1, new java.math.BigDecimal("33.3")),
                new AiFeedbackRatingDistribution(5, 1, new java.math.BigDecimal("33.3"))
        ));
        request.setFeedbackTexts(java.util.List.of("讲解清晰", "时间有点紧"));
        return request;
    }

    @Test
    void 活动反馈分析结构化结果解析成功() {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":44,"
                + "\"content\":{"
                + "\"overall_summary\":\"整体反馈较好\","
                + "\"satisfaction_analysis\":\"满意度较高\","
                + "\"strengths\":[\"讲解清晰\"],"
                + "\"problems\":[\"时间偏紧\"],"
                + "\"organization_feedback\":\"组织顺畅\","
                + "\"content_feedback\":\"内容实用\","
                + "\"improvement_suggestions\":[\"优化时间\"],"
                + "\"positive_feedback\":[\"认可讲解\"],"
                + "\"negative_feedback\":[\"时间紧张\"],"
                + "\"limitations\":\"样本量有限\"}}";
        respond("/api/v1/ai/activity-feedback-analysis", 200, body);

        AiActivityFeedbackResultVO result = client.analyzeActivityFeedback(feedbackRequest());

        assertEquals("qwen3.8-max", result.getModel());
        assertEquals(44, result.getDurationMs());
        assertEquals("整体反馈较好", result.getContent().getOverallSummary());
        assertEquals(1, result.getContent().getStrengths().size());
        assertEquals("时间紧张", result.getContent().getNegativeFeedback().get(0));
        assertEquals("/api/v1/ai/activity-feedback-analysis", lastPath.get());
    }

    @Test
    void 活动反馈分析缺少字段时返回格式异常() {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":1,"
                + "\"content\":{\"overall_summary\":\"总结\"}}";
        respond("/api/v1/ai/activity-feedback-analysis", 200, body);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.analyzeActivityFeedback(feedbackRequest()));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void 活动反馈分析列表字段类型错误时返回格式异常() {
        String body = "{\"success\":true,\"model\":\"qwen3.8-max\",\"duration_ms\":1,"
                + "\"content\":{\"overall_summary\":\"总结\",\"satisfaction_analysis\":\"满意度\","
                + "\"strengths\":\"不是数组\",\"problems\":[],\"organization_feedback\":\"组织\","
                + "\"content_feedback\":\"内容\",\"improvement_suggestions\":[],"
                + "\"positive_feedback\":[],\"negative_feedback\":[],\"limitations\":\"限制\"}}";
        respond("/api/v1/ai/activity-feedback-analysis", 200, body);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.analyzeActivityFeedback(feedbackRequest()));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void 活动反馈分析上游429返回繁忙提示() {
        respond("/api/v1/ai/activity-feedback-analysis", 429, "{\"success\":false}");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.analyzeActivityFeedback(feedbackRequest()));
        assertTrue(ex.getMessage().contains("繁忙"));
    }

    @Test
    void 活动反馈分析连接失败返回不可用提示() {
        properties.setBaseUrl("http://127.0.0.1:1");
        client = new AiServiceClient(properties, new ObjectMapper());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.analyzeActivityFeedback(feedbackRequest()));
        assertTrue(ex.getMessage().contains("暂时不可用"));
    }

    @Test
    void 活动反馈分析上游500返回不可用提示() {
        respond("/api/v1/ai/activity-feedback-analysis", 500, "{\"success\":false}");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.analyzeActivityFeedback(feedbackRequest()));
        assertTrue(ex.getMessage().contains("暂时不可用"));
    }

    @Test
    void 未配置基础地址时拒绝调用() {
        properties.setBaseUrl("");
        client = new AiServiceClient(properties, new ObjectMapper());
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("未配置"));
    }

    @Test
    void 不存在的基础地址协议时拒绝调用() {
        properties.setBaseUrl("localhost:8001");
        client = new AiServiceClient(properties, new ObjectMapper());
        BusinessException ex = assertThrows(BusinessException.class, () -> client.generateText("hello"));
        assertTrue(ex.getMessage().contains("配置不正确"));
    }
}

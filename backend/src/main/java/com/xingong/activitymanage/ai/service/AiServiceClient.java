package com.xingong.activitymanage.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.ai.config.AiServiceProperties;
import com.xingong.activitymanage.ai.dto.AiActivityFeedbackRequest;
import com.xingong.activitymanage.ai.dto.AiActivityInterestTagRequest;
import com.xingong.activitymanage.ai.dto.AiActivityPlanRequest;
import com.xingong.activitymanage.ai.dto.AiTagClassifyCategory;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackAnalysisVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanDetailVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanVO;
import com.xingong.activitymanage.ai.vo.AiCustomInterestTagSuggestionVO;
import com.xingong.activitymanage.ai.vo.AiInterestTagSuggestionVO;
import com.xingong.activitymanage.ai.vo.AiStructuredResultVO;
import com.xingong.activitymanage.ai.vo.AiTagClassifyResultVO;
import com.xingong.activitymanage.ai.vo.AiTextResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring Boot -> 独立 FastAPI AI 服务的统一客户端。
 *
 * <p>职责边界：只负责 HTTP 调用、超时、状态码/响应格式转换；不实现活动策划、成长分析、
 * 智能咨询等业务，也不把 AI 服务的 Base URL、X-AI-Service-Token 返回给前端。</p>
 */
@Service
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);
    private static final String TEXT_PATH = "/api/v1/ai/test-generation";
    private static final String STRUCTURED_PATH = "/api/v1/ai/test-structured-generation";
    private static final String ACTIVITY_PLAN_PATH = "/api/v1/ai/activity-plan";
    private static final String TAG_CLASSIFY_PATH = "/api/v1/ai/tag-classify";
    private static final String ACTIVITY_INTEREST_TAGS_PATH = "/api/v1/ai/activity-interest-tags";
    private static final String ACTIVITY_FEEDBACK_ANALYSIS_PATH = "/api/v1/ai/activity-feedback-analysis";
    /** 标签分类只做短文本判断，超时远小于活动策划 */
    private static final long TAG_CLASSIFY_TIMEOUT_MS = 20000L;
    private static final long INTEREST_TAGS_TIMEOUT_MS = 60000L;
    private static final long FEEDBACK_ANALYSIS_TIMEOUT_MS = 90000L;

    private final AiServiceProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiServiceClient(AiServiceProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
    }

    public AiTextResultVO generateText(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", prompt);
        JsonNode root = post(TEXT_PATH, body);
        requireSuccess(root);
        String model = text(root, "model", true);
        String content = text(root, "content", true);
        int duration = root.path("duration_ms").asInt(0);
        log.debug("AI 文本调用成功 model={} durationMs={}", model, duration);

        AiTextResultVO vo = new AiTextResultVO();
        vo.setModel(model);
        vo.setContent(content);
        vo.setDurationMs(duration);
        return vo;
    }

    public AiStructuredResultVO generateStructured(String topic) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("topic", topic);
        JsonNode root = post(STRUCTURED_PATH, body);
        requireSuccess(root);
        String model = text(root, "model", true);
        JsonNode content = root.path("content");
        if (!content.isObject()) {
            throw formatError();
        }
        String activityName = text(content, "activity_name", true);
        String activityGoal = text(content, "activity_goal", true);
        String activityDescription = text(content, "activity_description", true);
        JsonNode processNode = content.path("activity_process");
        if (!processNode.isArray()) {
            throw formatError();
        }
        List<String> process = new ArrayList<>();
        for (JsonNode item : processNode) {
            if (!item.isTextual()) {
                throw formatError();
            }
            process.add(item.asText());
        }
        int duration = root.path("duration_ms").asInt(0);
        log.debug("AI 结构化调用成功 model={} durationMs={}", model, duration);

        AiActivityPlanVO plan = new AiActivityPlanVO();
        plan.setActivityName(activityName);
        plan.setActivityGoal(activityGoal);
        plan.setActivityDescription(activityDescription);
        plan.setActivityProcess(process);
        AiStructuredResultVO vo = new AiStructuredResultVO();
        vo.setModel(model);
        vo.setContent(plan);
        vo.setDurationMs(duration);
        return vo;
    }

    public AiActivityPlanResultVO generateActivityPlan(AiActivityPlanRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("topic", request.getTopic());
        body.put("activity_type", request.getActivityType());
        body.put("goal", request.getGoal());
        body.put("target_audience", request.getTargetAudience());
        body.put("expected_participants", request.getExpectedParticipants());
        body.put("schedule", request.getSchedule());
        body.put("location", request.getLocation());
        body.put("budget", request.getBudget());
        body.put("additional_requirements", request.getAdditionalRequirements());
        JsonNode root = post(ACTIVITY_PLAN_PATH, body);
        requireSuccess(root);
        String model = text(root, "model", true);
        JsonNode content = root.path("content");
        if (!content.isObject()) {
            throw formatError();
        }
        AiActivityPlanDetailVO plan = new AiActivityPlanDetailVO();
        plan.setActivityName(text(content, "activity_name", true));
        plan.setBackgroundAndPurpose(text(content, "background_and_purpose", true));
        plan.setActivityDescription(text(content, "activity_description", true));
        plan.setTargetAudience(text(content, "target_audience", true));

        JsonNode timeLocation = content.path("time_and_location");
        if (!timeLocation.isObject()) {
            throw formatError();
        }
        AiActivityPlanDetailVO.TimeLocation timeLocationVO = new AiActivityPlanDetailVO.TimeLocation();
        timeLocationVO.setTime(text(timeLocation, "time", true));
        timeLocationVO.setLocation(text(timeLocation, "location", true));
        plan.setTimeAndLocation(timeLocationVO);

        plan.setActivityProcess(parseArray(content, "activity_process", node -> {
            AiActivityPlanDetailVO.ProcessStep step = new AiActivityPlanDetailVO.ProcessStep();
            step.setStage(text(node, "stage", true));
            step.setTime(text(node, "time", true));
            step.setContent(text(node, "content", true));
            return step;
        }));
        plan.setStaffing(parseArray(content, "staffing", node -> {
            AiActivityPlanDetailVO.Staffing staff = new AiActivityPlanDetailVO.Staffing();
            staff.setRole(text(node, "role", true));
            staff.setResponsibility(text(node, "responsibility", true));
            return staff;
        }));
        plan.setMaterials(parseArray(content, "materials", node -> {
            AiActivityPlanDetailVO.Material material = new AiActivityPlanDetailVO.Material();
            material.setItem(text(node, "item", true));
            material.setQuantity(text(node, "quantity", true));
            material.setNote(text(node, "note", false));
            return material;
        }));
        plan.setBudgetSuggestions(parseArray(content, "budget_suggestions", node -> {
            AiActivityPlanDetailVO.BudgetItem budget = new AiActivityPlanDetailVO.BudgetItem();
            budget.setItem(text(node, "item", true));
            budget.setQuantity(optionalText(node, "quantity"));
            budget.setAmount(parseAmount(node));
            budget.setNote(optionalText(node, "note"));
            return budget;
        }));

        plan.setPromotionPlan(text(content, "promotion_plan", true));
        plan.setRiskAndEmergencyPlan(text(content, "risk_and_emergency_plan", true));
        plan.setEvaluationMethod(text(content, "evaluation_method", true));
        int duration = root.path("duration_ms").asInt(0);
        log.debug("AI 活动策划调用成功 model={} durationMs={}", model, duration);

        AiActivityPlanResultVO vo = new AiActivityPlanResultVO();
        vo.setModel(model);
        vo.setContent(plan);
        vo.setDurationMs(duration);
        return vo;
    }

    /**
     * 自定义标签语义分类：由 AI 判断兴趣/技能并推荐现有一级分类。
     * 结果仍需调用方用数据库中的分类与标签重新校验。
     */
    public AiTagClassifyResultVO classifyTag(String tagName, Integer tagType, String description,
                                             List<AiTagClassifyCategory> categories) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tag_name", tagName);
        body.put("tag_type", tagType);
        body.put("description", description);
        body.put("categories", categories);
        JsonNode root = post(TAG_CLASSIFY_PATH, body, TAG_CLASSIFY_TIMEOUT_MS);
        requireSuccess(root);
        JsonNode content = root.path("content");
        if (!content.isObject()) {
            throw formatError();
        }
        JsonNode typeNode = content.path("tag_type");
        if (!typeNode.isIntegralNumber()) {
            throw formatError();
        }
        JsonNode categoryNode = content.path("category_id");
        if (!categoryNode.isIntegralNumber()) {
            throw formatError();
        }
        JsonNode confidenceNode = content.path("confidence");
        if (!confidenceNode.isNumber()) {
            throw formatError();
        }
        double confidence = confidenceNode.asDouble();
        if (confidence < 0 || confidence > 1) {
            throw formatError();
        }
        String reason = text(content, "reason", true);
        long suggested = optionalLong(content, "suggested_existing_tag_id");

        AiTagClassifyResultVO vo = new AiTagClassifyResultVO();
        vo.setTagType(typeNode.asInt());
        vo.setCategoryId(categoryNode.asLong());
        vo.setConfidence(confidence);
        vo.setReason(reason);
        vo.setSuggestedExistingTagId(suggested == 0L ? null : suggested);
        vo.setDurationMs(root.path("duration_ms").asInt(0));
        log.debug("AI 标签分类调用成功 tagType={} categoryId={} durationMs={}",
                vo.getTagType(), vo.getCategoryId(), vo.getDurationMs());
        return vo;
    }

    /**
     * 活动兴趣标签建议：AI 只能从传入的公共兴趣标签候选中选择；
     * 调用方仍需按数据库重新校验标签ID、类型、审核与启用状态。
     */
    public AiActivityInterestTagResultVO generateActivityInterestTags(
            AiActivityInterestTagRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("activity_name", request.getActivityName());
        body.put("keywords", request.getKeywords());
        body.put("goal", request.getGoal());
        body.put("description", request.getDescription());
        body.put("activity_type", request.getActivityType());
        body.put("categories", request.getCategories());
        body.put("tags", request.getTags());
        JsonNode root = post(ACTIVITY_INTEREST_TAGS_PATH, body, INTEREST_TAGS_TIMEOUT_MS);
        requireSuccess(root);
        JsonNode content = root.path("content");
        if (!content.isObject()) {
            throw formatError();
        }

        AiActivityInterestTagResultVO vo = new AiActivityInterestTagResultVO();
        vo.setInterestTags(parseArray(content, "interest_tags", node -> {
            JsonNode tagId = node.path("tag_id");
            if (!tagId.isIntegralNumber()) {
                throw formatError();
            }
            AiInterestTagSuggestionVO item = new AiInterestTagSuggestionVO();
            item.setTagId(tagId.asLong());
            item.setTagName(text(node, "tag_name", true));
            item.setReason(text(node, "reason", true));
            item.setConfidence(confidence(node));
            return item;
        }));
        vo.setCustomTagSuggestions(parseArray(content, "custom_tag_suggestions", node -> {
            AiCustomInterestTagSuggestionVO item = new AiCustomInterestTagSuggestionVO();
            item.setTagName(text(node, "tag_name", true));
            item.setCategoryName(text(node, "category_name", true));
            item.setReason(text(node, "reason", true));
            item.setConfidence(confidence(node));
            return item;
        }));
        vo.setDurationMs(root.path("duration_ms").asInt(0));
        log.debug("AI 活动兴趣标签调用成功 count={} durationMs={}",
                vo.getInterestTags().size(), vo.getDurationMs());
        return vo;
    }

    private double confidence(JsonNode node) {
        JsonNode value = node.path("confidence");
        if (!value.isNumber()) {
            throw formatError();
        }
        double confidence = value.asDouble();
        if (confidence < 0 || confidence > 1) {
            throw formatError();
        }
        return confidence;
    }

    /**
     * 活动反馈分析：只发送后端匿名化后的评分统计与文字评价。
     * 结构化响应任一字段缺失或类型非法时抛出格式异常，不返回空分析。
     */
    public AiActivityFeedbackResultVO analyzeActivityFeedback(AiActivityFeedbackRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("activity_name", request.getActivityName());
        body.put("activity_type", request.getActivityType());
        body.put("total_evaluations", request.getTotalEvaluations());
        body.put("average_rating", request.getAverageRating());
        body.put("text_evaluation_count", request.getTextEvaluationCount());
        body.put("rating_distribution", request.getRatingDistribution());
        body.put("feedback_texts", request.getFeedbackTexts());
        JsonNode root = post(ACTIVITY_FEEDBACK_ANALYSIS_PATH, body, FEEDBACK_ANALYSIS_TIMEOUT_MS);
        requireSuccess(root);
        JsonNode content = root.path("content");
        if (!content.isObject()) {
            throw formatError();
        }

        AiActivityFeedbackAnalysisVO analysis = new AiActivityFeedbackAnalysisVO();
        analysis.setOverallSummary(text(content, "overall_summary", true));
        analysis.setSatisfactionAnalysis(text(content, "satisfaction_analysis", true));
        analysis.setStrengths(stringArray(content, "strengths"));
        analysis.setProblems(stringArray(content, "problems"));
        analysis.setOrganizationFeedback(text(content, "organization_feedback", true));
        analysis.setContentFeedback(text(content, "content_feedback", true));
        analysis.setImprovementSuggestions(stringArray(content, "improvement_suggestions"));
        analysis.setPositiveFeedback(stringArray(content, "positive_feedback"));
        analysis.setNegativeFeedback(stringArray(content, "negative_feedback"));
        analysis.setLimitations(text(content, "limitations", true));

        AiActivityFeedbackResultVO vo = new AiActivityFeedbackResultVO();
        vo.setModel(text(root, "model", true));
        vo.setDurationMs(root.path("duration_ms").asInt(0));
        vo.setContent(analysis);
        log.debug("AI 活动反馈分析成功 model={} durationMs={}", vo.getModel(), vo.getDurationMs());
        return vo;
    }

    private List<String> stringArray(JsonNode parent, String field) {
        JsonNode array = parent.path(field);
        if (!array.isArray()) {
            throw formatError();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isTextual()) {
                throw formatError();
            }
            result.add(item.asText());
        }
        return result;
    }

    // ---------- HTTP ----------

    private JsonNode post(String path, Map<String, Object> body) {
        return post(path, body, properties.getReadTimeoutMs());
    }

    private JsonNode post(String path, Map<String, Object> body, long timeoutMs) {
        String baseUrl = normalizeBaseUrl(properties.getBaseUrl());
        URI uri;
        try {
            uri = URI.create(baseUrl + path);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务地址配置不正确");
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务请求参数序列化失败");
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        String token = properties.getServiceToken();
        if (token != null && !token.trim().isEmpty()) {
            builder.header("X-AI-Service-Token", token.trim());
        }

        long started = System.currentTimeMillis();
        try {
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long duration = System.currentTimeMillis() - started;
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                log.warn("AI 服务调用失败 status={} path={} durationMs={}", status, path, duration);
                throw statusError(status);
            }
            if (response.body() == null || response.body().trim().isEmpty()) {
                log.warn("AI 服务返回空响应 path={} durationMs={}", path, duration);
                throw formatError();
            }
            try {
                JsonNode root = objectMapper.readTree(response.body());
                if (root == null) {
                    throw formatError();
                }
                return root;
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                log.warn("AI 服务响应不是合法 JSON path={} durationMs={}", path, duration);
                throw formatError();
            }
        } catch (HttpTimeoutException e) {
            log.warn("AI 服务调用超时 path={} durationMs={}", path, System.currentTimeMillis() - started);
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务响应超时，请稍后重试");
        } catch (ConnectException e) {
            log.warn("AI 服务连接失败 path={} durationMs={}", path, System.currentTimeMillis() - started);
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务暂时不可用，请稍后重试");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务调用被中断，请稍后重试");
        } catch (IOException e) {
            log.warn("AI 服务调用异常 path={} durationMs={}", path, System.currentTimeMillis() - started);
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务暂时不可用，请稍后重试");
        }
    }

    private String normalizeBaseUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务地址未配置");
        }
        String value = raw.trim();
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(), "AI 服务地址配置不正确");
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private BusinessException statusError(int status) {
        if (status == 401) {
            return new BusinessException(ResultCode.BUSINESS_ERROR.getCode(),
                    "AI 服务认证失败，请联系管理员检查服务间 Token");
        }
        if (status == 429) {
            return new BusinessException(ResultCode.BUSINESS_ERROR.getCode(),
                    "AI 服务繁忙，请稍后重试");
        }
        return new BusinessException(ResultCode.BUSINESS_ERROR.getCode(),
                "AI 服务暂时不可用，请稍后重试");
    }

    private void requireSuccess(JsonNode root) {
        if (!root.isObject() || !root.path("success").asBoolean(false)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR.getCode(),
                    "AI 服务调用失败，请稍后重试");
        }
    }

    private <T> List<T> parseArray(JsonNode parent, String field,
                                   java.util.function.Function<JsonNode, T> parser) {
        JsonNode array = parent.path(field);
        if (!array.isArray()) {
            throw formatError();
        }
        List<T> result = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isObject()) {
                throw formatError();
            }
            result.add(parser.apply(item));
        }
        return result;
    }

    /** 模型金额必须是 JSON number 或 null；字符串、JSON 片段一律拒绝。 */
    private java.math.BigDecimal parseAmount(JsonNode node) {
        JsonNode amount = node.path("amount");
        if (amount.isMissingNode() || amount.isNull()) {
            return null;
        }
        if (!amount.isNumber()) {
            throw formatError();
        }
        java.math.BigDecimal value = amount.decimalValue();
        if (value.signum() < 0) {
            throw formatError();
        }
        return value;
    }

    /** 可选整数ID：缺失/null 返回 0，非整数值视为格式异常。 */
    private long optionalLong(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return 0L;
        }
        if (!value.isIntegralNumber()) {
            throw formatError();
        }
        return value.asLong();
    }

    private String optionalText(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw formatError();
        }
        return value.asText();
    }

    private String text(JsonNode node, String field, boolean required) {
        JsonNode value = node.path(field);
        if (!value.isTextual() || (required && value.asText().trim().isEmpty())) {
            throw formatError();
        }
        return value.asText();
    }

    private BusinessException formatError() {
        return new BusinessException(ResultCode.BUSINESS_ERROR.getCode(),
                "AI 服务返回数据格式异常，请稍后重试");
    }
}

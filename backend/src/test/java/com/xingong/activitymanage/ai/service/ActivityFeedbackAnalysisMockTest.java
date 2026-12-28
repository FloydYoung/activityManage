package com.xingong.activitymanage.ai.service;

import com.xingong.activitymanage.activity.entity.Evaluation;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.EvaluationMapper;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.ai.dto.AiActivityFeedbackRequest;
import com.xingong.activitymanage.ai.vo.ActivityFeedbackAnalysisResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackAnalysisVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 活动反馈分析的纯 Mock 单元测试：不启动 Spring、不连接数据库、不调用真实 AI。
 */
@ExtendWith(MockitoExtension.class)
class ActivityFeedbackAnalysisMockTest {

    private static final long ACTIVITY_ID = 100L;
    private static final long OWNER_ID = 200L;
    private static final long ADMIN_ID = 300L;

    @Mock
    private ActivityMapper activityMapper;

    @Mock
    private EvaluationMapper evaluationMapper;

    @Mock
    private AiServiceClient aiServiceClient;

    @InjectMocks
    private ActivityFeedbackAnalysisService service;

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p24mock");
        loginUser.setRoles(List.of(roles));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    private ActivityVO activity(long creatorId) {
        ActivityVO vo = new ActivityVO();
        vo.setId(ACTIVITY_ID);
        vo.setActivityName("AI 反馈模拟活动");
        vo.setTypeName("学术讲座");
        vo.setCreatorId(creatorId);
        return vo;
    }

    private Evaluation evaluation(int rating, String content) {
        Evaluation evaluation = new Evaluation();
        evaluation.setRating(rating);
        evaluation.setContent(content);
        return evaluation;
    }

    private List<Evaluation> tenEvaluationsWithText() {
        List<Evaluation> list = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            list.add(evaluation(5, "讲师讲解清晰，内容实用（5星反馈" + i + "）"));
        }
        list.add(evaluation(4, "现场组织有序（4星反馈1）"));
        list.add(evaluation(4, "希望增加现场互动（4星反馈2）"));
        list.add(evaluation(3, "活动时间安排较紧（3星反馈1）"));
        list.add(evaluation(3, "部分内容节奏较快（3星反馈2）"));
        list.add(evaluation(2, "希望优化时间分配（2星反馈）"));
        return list;
    }

    private AiActivityFeedbackResultVO validAiResult() {
        AiActivityFeedbackAnalysisVO analysis = new AiActivityFeedbackAnalysisVO();
        analysis.setOverallSummary("整体反馈较好，存在时间与互动方面的改进空间");
        analysis.setSatisfactionAnalysis("平均分 4.1，整体满意度较高");
        analysis.setStrengths(List.of("讲解清晰", "内容实用", "组织有序"));
        analysis.setProblems(List.of("互动较少", "时间较紧"));
        analysis.setOrganizationFeedback("现场组织有序，但节奏可优化");
        analysis.setContentFeedback("内容实用，部分节奏较快");
        analysis.setImprovementSuggestions(List.of("增加互动环节", "优化时间分配", "提供讲义"));
        analysis.setPositiveFeedback(List.of("认可讲解与内容"));
        analysis.setNegativeFeedback(List.of("互动不足、节奏偏快"));
        analysis.setLimitations("10 条评价均为模拟数据，样本量有限");

        AiActivityFeedbackResultVO result = new AiActivityFeedbackResultVO();
        result.setModel("qwen3.8-max");
        result.setDurationMs(123);
        result.setContent(analysis);
        return result;
    }

    @Test
    void 十条评价统计准确_评分分布和平均分四舍五入为41() {
        setAuth(ADMIN_ID, "ADMIN");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(tenEvaluationsWithText());
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(validAiResult());

        ActivityFeedbackAnalysisResultVO result = service.analyze(ACTIVITY_ID);

        assertEquals(10, result.getStatistics().getTotalEvaluations());
        assertEquals(0, new BigDecimal("4.1").compareTo(result.getStatistics().getAverageRating()));
        assertNotEquals(0, new BigDecimal("4.2").compareTo(result.getStatistics().getAverageRating()));
        assertEquals(10, result.getStatistics().getTextEvaluationCount());
        assertEquals(10, result.getAnalyzedEvaluationCount());
        assertEquals(10, result.getStatistics().getAnalyzedTextCount());
        assertEquals(0, result.getStatistics().getDistribution().get(0).getCount());
        assertEquals(1, result.getStatistics().getDistribution().get(1).getCount());
        assertEquals(2, result.getStatistics().getDistribution().get(2).getCount());
        assertEquals(2, result.getStatistics().getDistribution().get(3).getCount());
        assertEquals(5, result.getStatistics().getDistribution().get(4).getCount());
        assertEquals(0, new BigDecimal("10.0").compareTo(
                result.getStatistics().getDistribution().get(1).getPercentage()));

        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        AiActivityFeedbackRequest request = captor.getValue();
        assertEquals(10, request.getTotalEvaluations());
        assertEquals(10, request.getFeedbackTexts().size());
        assertEquals(0, new BigDecimal("4.1").compareTo(request.getAverageRating()));
        assertEquals(5, request.getRatingDistribution().size());
        assertNotNull(result.getAnalysis());
        assertEquals("qwen3.8-max", result.getModel());
    }

    @Test
    void 只有评分没有文字_发送空文字并补充局限性() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        List<Evaluation> ratingsOnly = new ArrayList<>();
        for (int rating : new int[]{5, 4, 3, 2, 1}) {
            ratingsOnly.add(evaluation(rating, null));
            ratingsOnly.add(evaluation(rating, "   "));
        }
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID)).thenReturn(ratingsOnly);
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(validAiResult());

        ActivityFeedbackAnalysisResultVO result = service.analyze(ACTIVITY_ID);

        assertEquals(10, result.getStatistics().getTotalEvaluations());
        assertEquals(0, result.getStatistics().getTextEvaluationCount());
        assertEquals(0, result.getStatistics().getAnalyzedTextCount());
        assertTrue(result.getAnalysis().getLimitations().contains("缺少文字评价"));
        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        assertTrue(captor.getValue().getFeedbackTexts().isEmpty());
    }

    @Test
    void 没有任何有效评价_不调用AI并返回业务提示() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(Collections.emptyList());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(ACTIVITY_ID));
        assertTrue(ex.getMessage().contains("暂无有效评价"));
        verify(aiServiceClient, never()).analyzeActivityFeedback(any());
    }

    @Test
    void 部分评价内容为空或空白_只统计有效文字() {
        setAuth(ADMIN_ID, "ADMIN");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        List<Evaluation> evaluations = new ArrayList<>(tenEvaluationsWithText());
        evaluations.set(0, evaluation(5, null));
        evaluations.set(1, evaluation(5, "   "));
        evaluations.set(2, evaluation(5, "\t\n"));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID)).thenReturn(evaluations);
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(validAiResult());

        ActivityFeedbackAnalysisResultVO result = service.analyze(ACTIVITY_ID);

        assertEquals(10, result.getStatistics().getTotalEvaluations());
        assertEquals(7, result.getStatistics().getTextEvaluationCount());
        assertEquals(7, result.getStatistics().getAnalyzedTextCount());
        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        assertEquals(7, captor.getValue().getFeedbackTexts().size());
    }

    @Test
    void 评价Mapper查询条件只接受有效报名() throws Exception {
        Path path = Path.of("src/main/resources/mapper/activity/EvaluationMapper.xml");
        String xml = Files.readString(path, StandardCharsets.UTF_8);
        int start = xml.indexOf("selectValidEvaluationsForAnalysis");
        assertTrue(start >= 0);
        int end = xml.indexOf("</select>", start);
        String query = xml.substring(start, end);
        assertTrue(query.contains("INNER JOIN registration"), "必须关联报名");
        assertTrue(query.contains("r.status = 1"), "只统计有效报名评价");
        assertFalse(query.contains("student_no"), "不得查询学号");
        assertFalse(query.contains("real_name"), "不得查询姓名");
    }

    @Test
    void 手机号邮箱证件号学号和账号均被脱敏() {
        String raw = "联系我：13800138000，邮箱 test@example.com，学号252821801，"
                + "证件号110101199001011234，账号abc_123";
        String anonymous = ActivityFeedbackAnalysisService.anonymizeText(raw);

        assertFalse(anonymous.contains("13800138000"));
        assertFalse(anonymous.contains("test@example.com"));
        assertFalse(anonymous.contains("252821801"));
        assertFalse(anonymous.contains("110101199001011234"));
        assertFalse(anonymous.contains("abc_123"));
        assertTrue(anonymous.contains("已脱敏"));
    }

    @Test
    void 管理员可以分析任意活动() {
        setAuth(ADMIN_ID, "ADMIN");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(tenEvaluationsWithText());
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(validAiResult());

        assertEquals(10, service.analyze(ACTIVITY_ID).getAnalyzedEvaluationCount());
    }

    @Test
    void 负责人可以分析本人活动() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(tenEvaluationsWithText());
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(validAiResult());

        assertEquals(10, service.analyze(ACTIVITY_ID).getAnalyzedEvaluationCount());
    }

    @Test
    void 负责人分析他人活动返回403且不调用AI() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID + 1));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(ACTIVITY_ID));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
        verify(aiServiceClient, never()).analyzeActivityFeedback(any());
    }

    @Test
    void 学生分析活动返回403且不调用AI() {
        setAuth(OWNER_ID, "STUDENT");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(ACTIVITY_ID));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
        verify(aiServiceClient, never()).analyzeActivityFeedback(any());
    }

    @Test
    void AI返回非法结构或异常时不被吞掉() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(tenEvaluationsWithText());
        when(aiServiceClient.analyzeActivityFeedback(any()))
                .thenThrow(new BusinessException("AI 服务返回数据格式异常，请稍后重试"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(ACTIVITY_ID));
        assertTrue(ex.getMessage().contains("格式异常"));
    }

    @Test
    void AI超时连接失败和限流均向上抛出() {
        setAuth(OWNER_ID, "ACTIVITY_OWNER");
        when(activityMapper.selectActivityVOById(ACTIVITY_ID)).thenReturn(activity(OWNER_ID));
        when(evaluationMapper.selectValidEvaluationsForAnalysis(ACTIVITY_ID))
                .thenReturn(tenEvaluationsWithText());

        for (String message : List.of(
                "AI 服务响应超时，请稍后重试",
                "AI 服务暂时不可用，请稍后重试",
                "AI 服务繁忙，请稍后重试")) {
            doThrow(new BusinessException(message))
                    .when(aiServiceClient).analyzeActivityFeedback(any());
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.analyze(ACTIVITY_ID));
            assertEquals(message, ex.getMessage());
        }
    }
}

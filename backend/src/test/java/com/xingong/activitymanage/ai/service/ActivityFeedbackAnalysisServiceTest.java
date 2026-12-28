package com.xingong.activitymanage.ai.service;

import com.xingong.activitymanage.ai.dto.AiActivityFeedbackRequest;
import com.xingong.activitymanage.ai.vo.ActivityFeedbackAnalysisResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackAnalysisVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 活动反馈分析：统计口径、匿名化、权限与异常传播。
 */
@SpringBootTest
class ActivityFeedbackAnalysisServiceTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private ActivityFeedbackAnalysisService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private AiServiceClient aiServiceClient;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    private long createUser(String role) {
        int s = SEQ.incrementAndGet();
        String username = "p23fb" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P23反馈测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P23S" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId, String name) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'反馈分析活动','报告厅',NOW() - INTERVAL 2 DAY,NOW() - INTERVAL 1 DAY,"
                        + "NOW() - INTERVAL 4 DAY,NOW() - INTERVAL 2 DAY,50,4,?)",
                name + s, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?",
                Long.class, name + s);
        activityIds.add(aid);
        return aid;
    }

    private long createRegistration(long activityId, long studentId) {
        return createRegistration(activityId, studentId, 1);
    }

    private long createRegistration(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId);
    }

    private void addEvaluation(long registrationId, int rating, String content) {
        jdbcTemplate.update("INSERT INTO evaluation(registration_id, rating, content) VALUES(?,?,?)",
                registrationId, rating, content);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p23fb");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private AiActivityFeedbackResultVO aiResult() {
        AiActivityFeedbackAnalysisVO analysis = new AiActivityFeedbackAnalysisVO();
        analysis.setOverallSummary("整体反馈较好");
        analysis.setSatisfactionAnalysis("平均分较高");
        analysis.setStrengths(List.of("讲解清晰"));
        analysis.setProblems(List.of("时间安排偏紧"));
        analysis.setOrganizationFeedback("组织较顺畅");
        analysis.setContentFeedback("内容实用");
        analysis.setImprovementSuggestions(List.of("优化时间安排"));
        analysis.setPositiveFeedback(List.of("认可讲解"));
        analysis.setNegativeFeedback(List.of("时间紧张"));
        analysis.setLimitations("样本量有限");

        AiActivityFeedbackResultVO result = new AiActivityFeedbackResultVO();
        result.setModel("qwen3.8-max");
        result.setDurationMs(88);
        result.setContent(analysis);
        return result;
    }

    private long fixtureActivityWithEvaluations(long ownerId) {
        long studentUser = createUser("STUDENT");
        long studentId = createStudent(studentUser);
        long activityId = createActivity(ownerId, "P23反馈活动");
        long reg1 = createRegistration(activityId, studentId);
        addEvaluation(reg1, 5, "老师讲得很好，我的手机号13800138000，学号252821801");
        long student2User = createUser("STUDENT");
        long student2 = createStudent(student2User);
        long reg2 = createRegistration(activityId, student2);
        addEvaluation(reg2, 3, "时间安排有点紧");
        long student3User = createUser("STUDENT");
        long student3 = createStudent(student3User);
        long reg3 = createRegistration(activityId, student3);
        addEvaluation(reg3, 4, null);
        return activityId;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        studentIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 管理员分析_统计正确且发送匿名文字() {
        long admin = createUser("ADMIN");
        long owner = createUser("ACTIVITY_OWNER");
        long activityId = fixtureActivityWithEvaluations(owner);
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(aiResult());

        setAuth(admin, "ADMIN");
        ActivityFeedbackAnalysisResultVO result = service.analyze(activityId);

        assertEquals(3, result.getStatistics().getTotalEvaluations());
        assertEquals(0, new BigDecimal("4.0").compareTo(result.getStatistics().getAverageRating()));
        assertEquals(0, result.getStatistics().getDistribution().get(0).getCount());
        assertEquals(1, result.getStatistics().getDistribution().get(2).getCount());
        assertEquals(1, result.getStatistics().getDistribution().get(3).getCount());
        assertEquals(1, result.getStatistics().getDistribution().get(4).getCount());
        assertEquals(0, new BigDecimal("33.3").compareTo(
                result.getStatistics().getDistribution().get(2).getPercentage()));
        assertEquals(2, result.getStatistics().getTextEvaluationCount());
        assertEquals(3, result.getAnalyzedEvaluationCount());
        assertNotNull(result.getAnalysis());
        assertEquals("qwen3.8-max", result.getModel());

        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        AiActivityFeedbackRequest request = captor.getValue();
        assertEquals(3, request.getTotalEvaluations());
        assertEquals(2, request.getFeedbackTexts().size());
        String allText = String.join("|", request.getFeedbackTexts());
        assertFalse(allText.contains("13800138000"), "手机号必须脱敏");
        assertFalse(allText.contains("252821801"), "学号必须脱敏");
        assertTrue(allText.contains("老师讲得很好"));
        assertEquals(5, request.getRatingDistribution().size());
    }

    @Test
    void 负责人可分析本人活动_不能分析他人活动_学生不可分析() {
        long owner = createUser("ACTIVITY_OWNER");
        long other = createUser("ACTIVITY_OWNER");
        long studentUser = createUser("STUDENT");
        createStudent(studentUser);
        long activityId = fixtureActivityWithEvaluations(owner);
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(aiResult());

        setAuth(owner, "ACTIVITY_OWNER");
        assertEquals(3, service.analyze(activityId).getAnalyzedEvaluationCount());

        setAuth(other, "ACTIVITY_OWNER");
        BusinessException denied = assertThrows(BusinessException.class,
                () -> service.analyze(activityId));
        assertEquals(ResultCode.FORBIDDEN.getCode(), denied.getCode());

        setAuth(studentUser, "STUDENT");
        BusinessException studentDenied = assertThrows(BusinessException.class,
                () -> service.analyze(activityId));
        assertEquals(ResultCode.FORBIDDEN.getCode(), studentDenied.getCode());
    }

    @Test
    void 无评价时不调用AI并返回明确提示() {
        long owner = createUser("ACTIVITY_OWNER");
        long activityId = createActivity(owner, "P23无评价活动");
        setAuth(owner, "ACTIVITY_OWNER");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(activityId));
        assertTrue(ex.getMessage().contains("暂无有效评价"));
        verify(aiServiceClient, never()).analyzeActivityFeedback(any());
    }

    @Test
    void 只有评分没有文字时仍可分析并补充局限性() {
        long owner = createUser("ACTIVITY_OWNER");
        long studentUser = createUser("STUDENT");
        long studentId = createStudent(studentUser);
        long activityId = createActivity(owner, "P23仅评分活动");
        long reg = createRegistration(activityId, studentId);
        addEvaluation(reg, 5, null);
        addEvaluation(createRegistration(activityId, createStudent(createUser("STUDENT"))), 4, "   ");
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(aiResult());

        setAuth(owner, "ACTIVITY_OWNER");
        ActivityFeedbackAnalysisResultVO result = service.analyze(activityId);

        assertEquals(2, result.getStatistics().getTotalEvaluations());
        assertEquals(0, result.getStatistics().getTextEvaluationCount());
        assertEquals(0, result.getStatistics().getAnalyzedTextCount());
        assertTrue(result.getAnalysis().getLimitations().contains("缺少文字评价"));

        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        assertTrue(captor.getValue().getFeedbackTexts().isEmpty());
    }

    @Test
    void 无效报名对应的评价不参与统计() {
        long owner = createUser("ACTIVITY_OWNER");
        long studentUser = createUser("STUDENT");
        long studentId = createStudent(studentUser);
        long activityId = createActivity(owner, "P23无效评价活动");
        long validReg = createRegistration(activityId, studentId, 1);
        addEvaluation(validReg, 5, "有效评价");
        long otherStudent = createStudent(createUser("STUDENT"));
        long cancelledReg = createRegistration(activityId, otherStudent, 0);
        addEvaluation(cancelledReg, 1, "已取消报名的评价不应计入");
        when(aiServiceClient.analyzeActivityFeedback(any())).thenReturn(aiResult());

        setAuth(owner, "ACTIVITY_OWNER");
        ActivityFeedbackAnalysisResultVO result = service.analyze(activityId);

        assertEquals(1, result.getStatistics().getTotalEvaluations());
        assertEquals(0, new BigDecimal("5.0").compareTo(result.getStatistics().getAverageRating()));
        assertEquals(1, result.getStatistics().getTextEvaluationCount());

        ArgumentCaptor<AiActivityFeedbackRequest> captor =
                ArgumentCaptor.forClass(AiActivityFeedbackRequest.class);
        verify(aiServiceClient).analyzeActivityFeedback(captor.capture());
        assertEquals(1, captor.getValue().getTotalEvaluations());
        assertEquals(List.of("有效评价"), captor.getValue().getFeedbackTexts());
    }

    @Test
    void AI调用失败时异常向上抛出_不返回空分析() {
        long owner = createUser("ACTIVITY_OWNER");
        long activityId = fixtureActivityWithEvaluations(owner);
        when(aiServiceClient.analyzeActivityFeedback(any()))
                .thenThrow(new BusinessException("AI 服务响应超时，请稍后重试"));

        setAuth(owner, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(activityId));
        assertTrue(ex.getMessage().contains("超时"));
    }

    @Test
    void 活动不存在时明确提示() {
        long admin = createUser("ADMIN");
        setAuth(admin, "ADMIN");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.analyze(999_999_999L));
        assertTrue(ex.getMessage().contains("活动不存在"));
    }

    @Test
    void 匿名化规则覆盖手机邮箱证件账号和长数字() {
        String raw = "联系我：13800138000，邮箱 test@example.com，学号 252821801，"
                + "证件号 110101199001011234，账号 abc_123";
        String anonymous = ActivityFeedbackAnalysisService.anonymizeText(raw);
        assertFalse(anonymous.contains("13800138000"));
        assertFalse(anonymous.contains("test@example.com"));
        assertFalse(anonymous.contains("252821801"));
        assertFalse(anonymous.contains("110101199001011234"));
        assertFalse(anonymous.contains("abc_123"));
        assertTrue(anonymous.contains("已脱敏"));
    }
}

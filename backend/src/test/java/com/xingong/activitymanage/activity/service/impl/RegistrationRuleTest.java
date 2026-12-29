package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 报名业务规则审计（Phase 14-6）。
 *
 * <p>固化报名资格口径：仅 PUBLISHED/IN_PROGRESS 可报名；报名时间窗合法；专业/年级/班级为
 * 「同一维度内部 OR」，技能为「全部满足 AND」；未配置的维度保持「不限制」语义；
 * max_participants = 0 表示不限；取消后允许重新报名。</p>
 *
 * <p>本用例同时是 RegistrationService 公共能力抽取（getCurrentStudent / findRegistrationBlockers /
 * findTimeConflicts）后的行为回归护栏 —— 抽取不得改变任何原有判定。</p>
 */
@SpringBootTest
class RegistrationRuleTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** class_id = 3 → grade 3 / major 5（计科2301） */
    private static final long CLASS_ID = 3L;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p14reg" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P14报名规则测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P14R" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)", userId, no, CLASS_ID);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    /** 报名窗口开放中的活动（signup_start 在过去、signup_end 在活动开始前） */
    private long createOpenActivity(int status, int maxParticipants) {
        int s = SEQ.incrementAndGet();
        String name = "P14报名活动" + s;
        LocalDateTime start = LocalDateTime.now().plusDays(5);
        LocalDateTime end = start.plusHours(2);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,?,?,?)",
                name, start.format(FMT), end.format(FMT),
                LocalDateTime.now().minusDays(1).format(FMT), start.minusMinutes(1).format(FMT),
                maxParticipants, status, createUser());
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private void setSignupWindow(long activityId, LocalDateTime from, LocalDateTime to) {
        jdbcTemplate.update("UPDATE activity SET signup_start_time=?, signup_end_time=? WHERE id=?",
                from == null ? null : from.format(FMT), to == null ? null : to.format(FMT), activityId);
    }

    private void addMajorCondition(long activityId, Long... majorIds) {
        for (Long id : majorIds) {
            jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, major_id) VALUES(?,?)",
                    activityId, id);
        }
    }

    private void addGradeCondition(long activityId, Long... gradeIds) {
        for (Long id : gradeIds) {
            jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, grade_id) VALUES(?,?)",
                    activityId, id);
        }
    }

    private void addClassCondition(long activityId, Long... classIds) {
        for (Long id : classIds) {
            jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, class_id) VALUES(?,?)",
                    activityId, id);
        }
    }

    private void addSkillCondition(long activityId, Long... tagIds) {
        for (Long id : tagIds) {
            jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, tag_id) VALUES(?,?)",
                    activityId, id);
        }
    }

    private void addStudentSkill(long studentId, long tagId) {
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
    }

    private Long majorOf(long classId) {
        return jdbcTemplate.queryForObject(
                "SELECT g.major_id FROM student_class c INNER JOIN grade g ON g.id = c.grade_id "
                        + "WHERE c.id=?", Long.class, classId);
    }

    private Long gradeOf(long classId) {
        return jdbcTemplate.queryForObject(
                "SELECT grade_id FROM student_class WHERE id=?", Long.class, classId);
    }

    private List<Long> skillTagIds(int limit) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM tag WHERE tag_type=2 ORDER BY id LIMIT " + limit, Long.class);
    }

    private Long otherMajorId(long excluding) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM major WHERE id <> ? ORDER BY id LIMIT 1", Long.class, excluding);
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p14reg");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private long loginStudent() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        return userId;
    }

    private String registerError(long activityId) {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.register(activityId));
        return ex.getMessage();
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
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

    // ---------- 1. 活动状态 ----------

    @Test
    void 草稿活动_不可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.DRAFT, 100);
        assertTrue(registerError(activityId).contains("暂不可报名"));
    }

    @Test
    void 待审核活动_不可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PENDING, 100);
        assertTrue(registerError(activityId).contains("暂不可报名"));
    }

    @Test
    void 已取消活动_不可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.CANCELLED, 100);
        assertTrue(registerError(activityId).contains("暂不可报名"));
    }

    @Test
    void 已结束活动_不可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.ENDED, 100);
        assertTrue(registerError(activityId).contains("暂不可报名"));
    }

    @Test
    void 进行中活动_可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.IN_PROGRESS, 100);
        assertDoesNotThrow(() -> registrationService.register(activityId));
    }

    // ---------- 2. 报名时间窗 ----------

    @Test
    void 未到报名时间_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        setSignupWindow(activityId, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));
        assertTrue(registerError(activityId).contains("尚未到报名时间"));
    }

    @Test
    void 报名已截止_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        setSignupWindow(activityId, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(1));
        assertTrue(registerError(activityId).contains("报名时间已结束"));
    }

    @Test
    void 报名开始时间为空_不限制起始时间() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        // signup_start_time 可为空（表示不限起始），signup_end_time 为 NOT NULL
        setSignupWindow(activityId, null, LocalDateTime.now().plusDays(1));
        assertDoesNotThrow(() -> registrationService.register(activityId),
                "signup_start_time 为空时不应判定为「尚未到报名时间」");
    }

    // ---------- 3/4/5. 专业 / 年级 / 班级：同一维度内部 OR ----------

    @Test
    void 专业条件_命中其一即通过() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        Long myMajor = majorOf(CLASS_ID);
        addMajorCondition(activityId, otherMajorId(myMajor), myMajor);
        assertDoesNotThrow(() -> registrationService.register(activityId), "专业条件为 OR，命中其一应放行");
    }

    @Test
    void 专业条件_全部不命中_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        Long myMajor = majorOf(CLASS_ID);
        addMajorCondition(activityId, otherMajorId(myMajor));
        assertTrue(registerError(activityId).contains("专业不符合"));
    }

    @Test
    void 年级条件_命中其一即通过() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        Long myGrade = gradeOf(CLASS_ID);
        long otherGrade = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE id <> ? ORDER BY id LIMIT 1", Long.class, myGrade);
        addGradeCondition(activityId, otherGrade, myGrade);
        assertDoesNotThrow(() -> registrationService.register(activityId), "年级条件为 OR，命中其一应放行");
    }

    @Test
    void 年级条件_全部不命中_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        Long myGrade = gradeOf(CLASS_ID);
        long otherGrade = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE id <> ? ORDER BY id LIMIT 1", Long.class, myGrade);
        addGradeCondition(activityId, otherGrade);
        assertTrue(registerError(activityId).contains("年级不符合"));
    }

    @Test
    void 班级条件_命中其一即通过() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        long otherClass = jdbcTemplate.queryForObject(
                "SELECT id FROM student_class WHERE id <> ? ORDER BY id LIMIT 1", Long.class, CLASS_ID);
        addClassCondition(activityId, otherClass, CLASS_ID);
        assertDoesNotThrow(() -> registrationService.register(activityId), "班级条件为 OR，命中其一应放行");
    }

    @Test
    void 班级条件_全部不命中_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        long otherClass = jdbcTemplate.queryForObject(
                "SELECT id FROM student_class WHERE id <> ? ORDER BY id LIMIT 1", Long.class, CLASS_ID);
        addClassCondition(activityId, otherClass);
        assertTrue(registerError(activityId).contains("班级不符合"));
    }

    // ---------- 6. 技能：全部满足 AND ----------

    @Test
    void 技能条件_全部满足才通过() {
        long userId = createUser();
        long studentId = createStudent(userId);
        List<Long> skills = skillTagIds(2);
        addStudentSkill(studentId, skills.get(0));
        addStudentSkill(studentId, skills.get(1));
        setAuth(userId);

        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        addSkillCondition(activityId, skills.get(0), skills.get(1));
        assertDoesNotThrow(() -> registrationService.register(activityId), "技能条件为 AND，全部具备应放行");
    }

    @Test
    void 技能条件_缺少一个即拒绝() {
        long userId = createUser();
        long studentId = createStudent(userId);
        List<Long> skills = skillTagIds(2);
        addStudentSkill(studentId, skills.get(0));
        setAuth(userId);

        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        addSkillCondition(activityId, skills.get(0), skills.get(1));
        assertTrue(registerError(activityId).contains("技能条件不符合"), "技能条件为 AND，缺一不可");
    }

    @Test
    void 技能条件_学生无任何技能标签_拒绝() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        addSkillCondition(activityId, skillTagIds(1).get(0));
        assertTrue(registerError(activityId).contains("技能条件不符合"));
    }

    // ---------- 7. 未配置条件 = 不限制 ----------

    @Test
    void 未配置任何条件_可报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        assertDoesNotThrow(() -> registrationService.register(activityId));
    }

    // ---------- 9/10. 人数上限 ----------

    @Test
    void 人数上限为0_表示不限人数() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 0);
        // 先塞满 5 条有效报名，验证 0 不会被当成「已满」
        for (int i = 0; i < 5; i++) {
            long sid = createStudent(createUser());
            jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,1)",
                    activityId, sid);
        }
        assertDoesNotThrow(() -> registrationService.register(activityId), "max_participants=0 应表示不限人数");
    }

    @Test
    void 达到人数上限_拒绝且不超卖() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 2);
        for (int i = 0; i < 2; i++) {
            long sid = createStudent(createUser());
            jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,1)",
                    activityId, sid);
        }
        assertTrue(registerError(activityId).contains("人数已满"));
        Long valid = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, activityId);
        assertEquals(2L, valid, "超额报名不得落库");
    }

    @Test
    void 已取消的报名不占用名额() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 1);
        long sid = createStudent(createUser());
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,0)",
                activityId, sid);
        assertDoesNotThrow(() -> registrationService.register(activityId), "status=0 的取消记录不应占名额");
    }

    // ---------- 12. 取消后允许重新报名 ----------

    @Test
    void 取消后_允许重新报名() {
        loginStudent();
        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);

        registrationService.register(activityId);
        registrationService.cancel(activityId);
        assertDoesNotThrow(() -> registrationService.register(activityId), "取消后应允许重新报名");

        Long valid = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, activityId);
        assertEquals(1L, valid, "重新报名后有效报名应只有 1 条");
    }

    // ---------- 抽取后的公共能力与原口径一致 ----------

    @Test
    void 公共能力抽取_阻塞原因与报名拒绝口径一致() {
        long userId = createUser();
        long studentId = createStudent(userId);
        setAuth(userId);

        long activityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        addMajorCondition(activityId, otherMajorId(majorOf(CLASS_ID)));

        // findRegistrationBlockers 返回的失败原因，应与 register 抛出的一致
        List<String> blockers = registrationService.findRegistrationBlockers(
                activityOf(activityId), registrationService.getCurrentStudent());
        assertEquals(1, blockers.size(), "专业不符应产生 1 条阻塞原因");
        assertEquals(registerError(activityId), blockers.get(0), "阻塞原因文案必须与报名拒绝一致");

        // 无阻塞时返回空集合且不抛异常
        long okActivityId = createOpenActivity(ActivityStatus.PUBLISHED, 100);
        assertTrue(registrationService.findRegistrationBlockers(
                activityOf(okActivityId), registrationService.getCurrentStudent()).isEmpty());
        assertTrue(registrationService.findTimeConflicts(activityOf(okActivityId), studentId).isEmpty());
    }

    private com.xingong.activitymanage.activity.entity.Activity activityOf(long activityId) {
        return jdbcTemplate.queryForObject(
                "SELECT id, activity_name, type_id, status, start_time, end_time, signup_start_time, "
                        + "signup_end_time, max_participants, creator_id FROM activity WHERE id=?",
                (rs, rowNum) -> {
                    com.xingong.activitymanage.activity.entity.Activity a =
                            new com.xingong.activitymanage.activity.entity.Activity();
                    a.setId(rs.getLong("id"));
                    a.setActivityName(rs.getString("activity_name"));
                    a.setTypeId(rs.getLong("type_id"));
                    a.setStatus(rs.getInt("status"));
                    a.setStartTime(rs.getTimestamp("start_time") == null ? null
                            : rs.getTimestamp("start_time").toLocalDateTime());
                    a.setEndTime(rs.getTimestamp("end_time") == null ? null
                            : rs.getTimestamp("end_time").toLocalDateTime());
                    a.setSignupStartTime(rs.getTimestamp("signup_start_time") == null ? null
                            : rs.getTimestamp("signup_start_time").toLocalDateTime());
                    a.setSignupEndTime(rs.getTimestamp("signup_end_time") == null ? null
                            : rs.getTimestamp("signup_end_time").toLocalDateTime());
                    a.setMaxParticipants(rs.getInt("max_participants"));
                    a.setCreatorId(rs.getLong("creator_id"));
                    return a;
                }, activityId);
    }
}

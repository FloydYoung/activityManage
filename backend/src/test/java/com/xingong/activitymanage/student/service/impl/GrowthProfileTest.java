package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.constant.GrowthScoreConfig;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.vo.GrowthDimensionAverageVO;
import com.xingong.activitymanage.student.vo.GrowthDimensionVO;
import com.xingong.activitymanage.student.vo.GrowthIndicatorVO;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import com.xingong.activitymanage.student.vo.GrowthTypeDistributionVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 成长画像真实 SQL 口径测试。
 *
 * <p>全部夹具使用独立的专业/年级/班级和独立用户创建，结束后按外键顺序清理；
 * 统计年度使用 2001 年，避免与库中现有 2026 年业务数据相互影响。</p>
 */
@SpringBootTest
class GrowthProfileTest {

    private static final int TEST_YEAR = 2001;
    private static final int EMPTY_YEAR = 2002;
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private GrowthProfileService growthProfileService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();
    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser(int status) {
        int s = SEQ.incrementAndGet();
        String username = "growth" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,?)",
                username, "x", "成长画像测试学生", status);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(id);
        return id;
    }

    private long createStudent(long userId, long classId) {
        int s = SEQ.incrementAndGet();
        String studentNo = "G" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(id);
        return id;
    }

    private Org createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "成长画像专业" + s;
        String gradeName = "成长画像年级" + s;
        String className = "成长画像班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "gm" + s, majorName);
        Long majorId = jdbcTemplate.queryForObject("SELECT id FROM major WHERE major_name=?", Long.class, majorName);
        majorIds.add(majorId);
        jdbcTemplate.update("INSERT INTO grade(major_id, grade_name) VALUES(?,?)", majorId, gradeName);
        Long gradeId = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE major_id=? AND grade_name=?", Long.class, majorId, gradeName);
        gradeIds.add(gradeId);
        jdbcTemplate.update("INSERT INTO student_class(grade_id, class_name) VALUES(?,?)", gradeId, className);
        Long classId = jdbcTemplate.queryForObject(
                "SELECT id FROM student_class WHERE grade_id=? AND class_name=?", Long.class, gradeId, className);
        classIds.add(classId);
        return new Org(classId);
    }

    private long typeId(String typeCode) {
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM activity_type WHERE type_code=?", Long.class, typeCode);
        if (id == null) {
            throw new IllegalStateException("活动类型不存在: " + typeCode);
        }
        return id;
    }

    private long createActivity(long creatorId, String typeCode, int status, LocalDateTime start) {
        int s = SEQ.incrementAndGet();
        String name = "成长画像活动" + s;
        LocalDateTime end = start.plusHours(2);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,?,?,?,?,NULL,?,100,?,?)",
                name, typeId(typeCode), "成长画像测试", "测试地点",
                start.format(FMT), end.format(FMT), start.minusDays(1).format(FMT), status, creatorId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private long register(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId);
        registrationIds.add(id);
        return id;
    }

    private void checkIn(long registrationId, long operatorId, LocalDateTime checkTime) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?,?,?)",
                registrationId, checkTime.format(FMT), operatorId);
    }

    private void participate(long activityId, long studentId, long operatorId, LocalDateTime checkTime) {
        long registrationId = register(activityId, studentId, 1);
        checkIn(registrationId, operatorId, checkTime);
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("growth");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
        }
        for (long rid : registrationIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", rid);
        }
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
        }
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long cid : classIds) {
            jdbcTemplate.update("DELETE FROM student_class WHERE id=?", cid);
        }
        for (long gid : gradeIds) {
            jdbcTemplate.update("DELETE FROM grade WHERE id=?", gid);
        }
        for (long mid : majorIds) {
            jdbcTemplate.update("DELETE FROM major WHERE id=?", mid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        registrationIds.clear();
        studentIds.clear();
        classIds.clear();
        gradeIds.clear();
        majorIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 工具 ----------

    private GrowthDimensionVO dimension(GrowthProfileVO vo, String code) {
        return vo.getDimensions().stream()
                .filter(item -> code.equals(item.getCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少维度: " + code));
    }

    private GrowthIndicatorVO indicator(GrowthDimensionVO dimension, String name) {
        return dimension.getIndicators().stream()
                .filter(item -> name.equals(item.getName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少指标: " + name));
    }

    private void assertScore(String expected, BigDecimal actual) {
        assertNotNull(actual, "分数不应为 null");
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "期望 " + expected + "，实际 " + actual);
    }

    private record Org(long classId) {
    }

    // ---------- 1. 六维正常计算 ----------

    @Test
    void 六维正常计算并返回可追溯指标() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 3, 5, 9, 0);
        long a1 = createActivity(creatorId, "LECTURE", 4, base);
        long a2 = createActivity(creatorId, "LECTURE", 4, base.withMonth(3).withDayOfMonth(6));
        long a3 = createActivity(creatorId, "COMPETITION", 4, base.withMonth(4).withDayOfMonth(5));
        long a4 = createActivity(creatorId, "COMPETITION", 4, base.withMonth(4).withDayOfMonth(6));
        long a5 = createActivity(creatorId, "SPORTS", 4, base.withMonth(5).withDayOfMonth(5));
        long a6 = createActivity(creatorId, "SPORTS", 4, base.withMonth(5).withDayOfMonth(6));
        long a7 = createActivity(creatorId, "VOLUNTEER", 4, base.withMonth(5).withDayOfMonth(7));
        long a8 = createActivity(creatorId, "OTHER", 4, base.withMonth(5).withDayOfMonth(8));

        participate(a1, studentId, creatorId, base.withDayOfMonth(5).withHour(10));
        participate(a2, studentId, creatorId, base.withDayOfMonth(6).withHour(10));
        participate(a3, studentId, creatorId, base.withMonth(4).withDayOfMonth(5).withHour(10));
        participate(a4, studentId, creatorId, base.withMonth(4).withDayOfMonth(6).withHour(10));
        participate(a5, studentId, creatorId, base.withMonth(5).withDayOfMonth(5).withHour(10));
        participate(a6, studentId, creatorId, base.withMonth(5).withDayOfMonth(6).withHour(10));
        participate(a7, studentId, creatorId, base.withMonth(5).withDayOfMonth(7).withHour(10));
        participate(a8, studentId, creatorId, base.withMonth(5).withDayOfMonth(8).withHour(10));

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        assertEquals(TEST_YEAR, vo.getYear());
        assertNotNull(vo.getGrade());
        assertEquals(8, vo.getTotalParticipatedActivities());
        assertEquals(5, vo.getActivityTypeCount());
        assertEquals("AVAILABLE", vo.getDataStatus());

        GrowthDimensionVO breadth = dimension(vo, GrowthScoreConfig.CODE_BREADTH);
        assertTrue(breadth.isAvailable());
        assertScore("100.00", breadth.getScore());
        assertEquals(8, indicator(breadth, "实际参与活动数").getValue());
        assertEquals(5, indicator(breadth, "参与活动类型数").getValue());
        assertScore("0.60", indicator(breadth, "实际参与活动数").getWeight());
        assertScore("0.40", indicator(breadth, "参与活动类型数").getWeight());

        GrowthDimensionVO depth = dimension(vo, GrowthScoreConfig.CODE_DEPTH);
        assertScore("70.00", depth.getScore());
        assertEquals(3, indicator(depth, "有参与记录的月份数").getValue());

        GrowthDimensionVO practice = dimension(vo, GrowthScoreConfig.CODE_PRACTICE);
        assertScore("50.00", practice.getScore());
        assertEquals(1, practice.getIndicators().size());
        assertScore("1.00", practice.getIndicators().get(0).getWeight());

        GrowthDimensionVO innovation = dimension(vo, GrowthScoreConfig.CODE_INNOVATION);
        assertScore("100.00", innovation.getScore());
        assertEquals(4, innovation.getIndicators().get(0).getValue());

        GrowthDimensionVO culture = dimension(vo, GrowthScoreConfig.CODE_CULTURE);
        assertScore("50.00", culture.getScore());

        GrowthDimensionVO responsibility = dimension(vo, GrowthScoreConfig.CODE_RESPONSIBILITY);
        assertScore("25.00", responsibility.getScore());

        assertEquals(5, vo.getActivityTypeDistribution().size());
        assertEquals(1, vo.getActivityTypeDistribution().stream()
                .filter(item -> "其他".equals(item.getTypeName())).count());
        BigDecimal percentageSum = vo.getActivityTypeDistribution().stream()
                .map(GrowthTypeDistributionVO::getPercentage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertScore("100.00", percentageSum);
    }

    // ---------- 2. 同月多场只算一个月 ----------

    @Test
    void 同月多场活动只统计一个参与月份() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 6, 3, 9, 0);
        for (int i = 0; i < 3; i++) {
            long activityId = createActivity(creatorId, "LECTURE", 4, base.plusDays(i));
            participate(activityId, studentId, creatorId, base.plusDays(i).plusHours(1));
        }

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);
        GrowthDimensionVO depth = dimension(vo, GrowthScoreConfig.CODE_DEPTH);

        assertEquals(1, indicator(depth, "有参与记录的月份数").getValue());
        assertEquals(3, indicator(depth, "实际参与活动数").getValue());
        // 1/6*100*0.6 + 3/8*100*0.4 = 25.00
        assertScore("25.00", depth.getScore());
        // 3/8*100*0.6 + 1/5*100*0.4 = 30.50
        assertScore("30.50", dimension(vo, GrowthScoreConfig.CODE_BREADTH).getScore());
    }

    // ---------- 3. 目标值封顶 ----------

    @Test
    void 目标值达到后封顶100分() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 7, 1, 9, 0);
        for (int i = 0; i < 16; i++) {
            long activityId = createActivity(creatorId, "LECTURE", 4, base.plusDays(i));
            participate(activityId, studentId, creatorId, base.plusDays(i).plusHours(1));
        }

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);
        GrowthDimensionVO breadth = dimension(vo, GrowthScoreConfig.CODE_BREADTH);
        GrowthDimensionVO depth = dimension(vo, GrowthScoreConfig.CODE_DEPTH);

        assertScore("100.00", indicator(breadth, "实际参与活动数").getScore());
        assertScore("100.00", indicator(depth, "实际参与活动数").getScore());
        // 活动得分 100，类型覆盖 1/5*100=20 -> 100*0.6 + 20*0.4 = 68.00
        assertScore("68.00", breadth.getScore());
    }

    // ---------- 4. 有效零分 / 无机会 NULL ----------

    @Test
    void 有活动机会但未参与时正常计算零分_无机会时返回NULL() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        createStudent(userId, org.classId());
        setAuth(userId);

        // 年度内有学术讲座机会，但当前学生没有签到
        createActivity(creatorId, "LECTURE", 4, LocalDateTime.of(TEST_YEAR, 8, 1, 9, 0));

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);
        GrowthDimensionVO breadth = dimension(vo, GrowthScoreConfig.CODE_BREADTH);
        GrowthDimensionVO depth = dimension(vo, GrowthScoreConfig.CODE_DEPTH);
        GrowthDimensionVO practice = dimension(vo, GrowthScoreConfig.CODE_PRACTICE);
        GrowthDimensionVO innovation = dimension(vo, GrowthScoreConfig.CODE_INNOVATION);
        GrowthDimensionVO culture = dimension(vo, GrowthScoreConfig.CODE_CULTURE);

        assertTrue(breadth.isAvailable());
        assertScore("0.00", breadth.getScore());
        assertTrue(depth.isAvailable());
        assertScore("0.00", depth.getScore());
        // 没有学科竞赛机会 -> 实践不可用
        assertFalse(practice.isAvailable());
        assertNull(practice.getScore());
        // 有学术讲座机会 -> 创新可用但为 0 分
        assertTrue(innovation.isAvailable());
        assertScore("0.00", innovation.getScore());
        // 没有文体活动机会 -> 文化不可用
        assertFalse(culture.isAvailable());
        assertNull(culture.getScore());
        assertEquals("PARTIAL", vo.getDataStatus());

        GrowthProfileVO empty = growthProfileService.getProfile(EMPTY_YEAR);
        assertEquals("EMPTY", empty.getDataStatus());
        for (GrowthDimensionVO item : empty.getDimensions()) {
            assertFalse(item.isAvailable(), item.getCode() + " 不应可用");
            assertNull(item.getScore(), item.getCode() + " 分数应为 null");
        }
    }

    // ---------- 5. 权重归一化 ----------

    @Test
    void 不可用子指标剔除后剩余权重归一化() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 9, 1, 9, 0);
        long competition = createActivity(creatorId, "COMPETITION", 4, base);
        long lecture = createActivity(creatorId, "LECTURE", 4, base.plusDays(1));
        long sports = createActivity(creatorId, "SPORTS", 4, base.plusDays(2));
        long volunteer = createActivity(creatorId, "VOLUNTEER", 4, base.plusDays(3));
        participate(competition, studentId, creatorId, base.plusHours(1));
        participate(lecture, studentId, creatorId, base.plusDays(1).plusHours(1));
        participate(sports, studentId, creatorId, base.plusDays(2).plusHours(1));
        participate(volunteer, studentId, creatorId, base.plusDays(3).plusHours(1));

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        GrowthDimensionVO practice = dimension(vo, GrowthScoreConfig.CODE_PRACTICE);
        GrowthDimensionVO innovation = dimension(vo, GrowthScoreConfig.CODE_INNOVATION);
        GrowthDimensionVO culture = dimension(vo, GrowthScoreConfig.CODE_CULTURE);
        GrowthDimensionVO responsibility = dimension(vo, GrowthScoreConfig.CODE_RESPONSIBILITY);

        assertEquals(1, practice.getIndicators().size());
        assertScore("1.00", practice.getIndicators().get(0).getWeight());
        assertScore("25.00", practice.getScore());
        assertTrue(practice.getNote().contains("成果"));

        assertEquals(1, innovation.getIndicators().size());
        assertScore("1.00", innovation.getIndicators().get(0).getWeight());
        // 学术讲座 1 + 学科竞赛 1 = 2/4 = 50.00
        assertScore("50.00", innovation.getScore());
        assertTrue(innovation.getNote().contains("成果"));

        assertEquals(1, culture.getIndicators().size());
        assertScore("1.00", culture.getIndicators().get(0).getWeight());
        assertScore("25.00", culture.getScore());

        assertEquals(1, responsibility.getIndicators().size());
        assertScore("1.00", responsibility.getIndicators().get(0).getWeight());
        assertScore("25.00", responsibility.getScore());
    }

    // ---------- 6. 取消活动 / 无签到排除 ----------

    @Test
    void 取消活动和无签到记录不计入参与() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 10, 1, 9, 0);
        long cancelled = createActivity(creatorId, "COMPETITION", 5, base);
        participate(cancelled, studentId, creatorId, base.plusHours(1));
        long valid = createActivity(creatorId, "LECTURE", 4, base.plusDays(1));
        register(valid, studentId, 1); // 只有报名，没有签到

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        assertEquals(0, vo.getTotalParticipatedActivities());
        assertEquals(0, vo.getActivityTypeCount());
        assertTrue(vo.getActivityTypeDistribution().isEmpty());
        GrowthDimensionVO breadth = dimension(vo, GrowthScoreConfig.CODE_BREADTH);
        assertTrue(breadth.isAvailable(), "年度内仍有有效活动机会，应返回 0 分而不是 NULL");
        assertScore("0.00", breadth.getScore());
        GrowthDimensionVO practice = dimension(vo, GrowthScoreConfig.CODE_PRACTICE);
        assertFalse(practice.isAvailable(), "取消的学科竞赛不能提供实践机会");
    }

    // ---------- 7. 类型饼图 / 其他类型 ----------

    @Test
    void 类型饼图包含其他类型且占比合计100() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 11, 1, 9, 0);
        long lecture = createActivity(creatorId, "LECTURE", 4, base);
        long other = createActivity(creatorId, "OTHER", 4, base.plusDays(1));
        participate(lecture, studentId, creatorId, base.plusHours(1));
        participate(other, studentId, creatorId, base.plusDays(1).plusHours(1));

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        assertEquals(2, vo.getTotalParticipatedActivities());
        assertEquals(2, vo.getActivityTypeCount());
        assertEquals(2, vo.getActivityTypeDistribution().size());
        assertTrue(vo.getActivityTypeDistribution().stream()
                .anyMatch(item -> "其他".equals(item.getTypeName())));
        BigDecimal sum = vo.getActivityTypeDistribution().stream()
                .map(GrowthTypeDistributionVO::getPercentage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertScore("100.00", sum);
        vo.getActivityTypeDistribution().forEach(item -> assertScore("50.00", item.getPercentage()));
    }

    // ---------- 8. 年级平均：9 人不展示 ----------

    @Test
    void 年级平均排除本人且9人样本不展示() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long currentStudentId = createStudent(userId, org.classId());
        setAuth(userId);

        long activityId = createActivity(creatorId, "LECTURE", 4, LocalDateTime.of(TEST_YEAR, 12, 1, 9, 0));
        List<Long> peerStudents = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            long peerUserId = createUser(1);
            peerStudents.add(createStudent(peerUserId, org.classId()));
        }
        for (long peer : peerStudents) {
            participate(activityId, peer, creatorId,
                    LocalDateTime.of(TEST_YEAR, 12, 1, 10, 0));
        }
        participate(activityId, currentStudentId, creatorId,
                LocalDateTime.of(TEST_YEAR, 12, 1, 10, 0));

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        assertEquals(9, vo.getGradeAverage().getSampleCount(), "必须排除当前学生本人");
        assertFalse(vo.getGradeAverage().isAvailable(), "排除本人后只有9人，不展示平均");
        for (GrowthDimensionAverageVO item : vo.getGradeAverage().getDimensions()) {
            assertNull(item.getScore(), item.getCode() + " 样本不足时平均分应为 null");
        }
    }

    // ---------- 9. 年级平均：10 人展示、逐学生平均、维度独立样本 ----------

    @Test
    void 年级平均10人展示且按逐学生得分求平均() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 12, 1, 9, 0);
        List<Long> activities = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            activities.add(createActivity(creatorId, "LECTURE", 4, base.plusDays(i)));
        }

        List<Long> peers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            long peerUserId = createUser(1);
            peers.add(createStudent(peerUserId, org.classId()));
        }
        // 3 个学生分别参与 1/2/4 场，其余 7 人 0 场
        participate(activities.get(0), peers.get(0), creatorId, base.plusHours(1));
        for (int i = 0; i < 2; i++) {
            participate(activities.get(i), peers.get(1), creatorId, base.plusDays(i).plusHours(1));
        }
        for (int i = 0; i < 4; i++) {
            participate(activities.get(i), peers.get(2), creatorId, base.plusDays(i).plusHours(1));
        }

        // 禁用账号不能被计入年级样本；即使有参与记录
        long disabledUserId = createUser(0);
        long disabledStudentId = createStudent(disabledUserId, org.classId());
        for (long activity : activities) {
            participate(activity, disabledStudentId, creatorId, base.plusHours(1));
        }

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);

        assertEquals(10, vo.getGradeAverage().getSampleCount(), "禁用账号必须排除");
        assertTrue(vo.getGradeAverage().isAvailable(), "排除本人后有10人，应展示");

        GrowthDimensionAverageVO breadth = vo.getGradeAverage().getDimensions().stream()
                .filter(item -> GrowthScoreConfig.CODE_BREADTH.equals(item.getCode()))
                .findFirst().orElseThrow();
        assertEquals(10, breadth.getSampleCount(), "有活动机会时 0 分也是有效样本");
        // 1场: 15.50, 2场: 23.00, 4场: 38.00, 其余7人0分 -> (15.5+23+38)/10 = 7.65
        assertScore("7.65", breadth.getScore());

        GrowthDimensionAverageVO innovation = vo.getGradeAverage().getDimensions().stream()
                .filter(item -> GrowthScoreConfig.CODE_INNOVATION.equals(item.getCode()))
                .findFirst().orElseThrow();
        assertEquals(10, innovation.getSampleCount());
        // 1/4=25, 2/4=50, 4/4=100, 其余0 -> (25+50+100)/10 = 17.50
        assertScore("17.50", innovation.getScore());

        GrowthDimensionAverageVO culture = vo.getGradeAverage().getDimensions().stream()
                .filter(item -> GrowthScoreConfig.CODE_CULTURE.equals(item.getCode()))
                .findFirst().orElseThrow();
        assertEquals(0, culture.getSampleCount(), "年度内无文体活动机会，维度没有有效样本");
        assertNull(culture.getScore());
    }

    // ---------- 10. 重复签到 ----------

    @Test
    void 重复签到受唯一约束保护且活动只计一次() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        long studentId = createStudent(userId, org.classId());
        setAuth(userId);

        LocalDateTime base = LocalDateTime.of(TEST_YEAR, 8, 10, 9, 0);
        long activityId = createActivity(creatorId, "LECTURE", 4, base);
        long registrationId = register(activityId, studentId, 1);
        checkIn(registrationId, creatorId, base.plusHours(1));

        assertThrows(DuplicateKeyException.class,
                () -> checkIn(registrationId, creatorId, base.plusHours(2)),
                "同一报名只能有一条签到记录");

        GrowthProfileVO vo = growthProfileService.getProfile(TEST_YEAR);
        assertEquals(1, vo.getTotalParticipatedActivities());
        assertEquals(1, vo.getActivityTypeDistribution().get(0).getActivityCount());
    }

    // ---------- 11. 未来年度月份目标为零 ----------

    @Test
    void 未来年度尚未经过月份时不做除以零计算() {
        Org org = createOrg();
        long creatorId = createUser(1);
        long userId = createUser(1);
        createStudent(userId, org.classId());
        setAuth(userId);

        int futureYear = java.time.LocalDate.now().getYear() + 1;
        createActivity(creatorId, "LECTURE", 4,
                LocalDateTime.of(futureYear, 1, 5, 9, 0));

        GrowthProfileVO vo = growthProfileService.getProfile(futureYear);
        GrowthDimensionVO depth = dimension(vo, GrowthScoreConfig.CODE_DEPTH);

        assertTrue(depth.isAvailable(), "有活动机会时应返回有效的 0 分");
        assertEquals(1, depth.getIndicators().size(), "未经过的月份指标不应参与分母");
        assertEquals("实际参与活动数", depth.getIndicators().get(0).getName());
        assertScore("0.00", depth.getScore());
        assertTrue(depth.getNote().contains("尚未开始"));
    }

    // ---------- 12. 年份校验 ----------

    @Test
    void 非法年份被拒绝() {
        Org org = createOrg();
        long userId = createUser(1);
        createStudent(userId, org.classId());
        setAuth(userId);

        assertThrows(BusinessException.class, () -> growthProfileService.getProfile(1999));
        assertThrows(BusinessException.class, () -> growthProfileService.getProfile(2101));
    }
}

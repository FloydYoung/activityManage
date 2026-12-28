package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.DashboardService;
import com.xingong.activitymanage.activity.vo.dashboard.DashboardStatsVO;
import com.xingong.activitymanage.activity.vo.dashboard.HotActivityVO;
import com.xingong.activitymanage.activity.vo.dashboard.InterestTagVO;
import com.xingong.activitymanage.activity.vo.dashboard.NameValueVO;
import com.xingong.activitymanage.activity.vo.dashboard.TrendItemVO;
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
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 首页统计的真实 SQL 口径测试。
 *
 * <p>所有断言都限定在测试自建的活动负责人范围内（每位用例新建一个负责人，
 * 库里没有他的历史数据），因此可以与真实业务数据共存而不影响断言结果。
 * 夹具在 @AfterEach 中按外键顺序清理，不修改任何既有业务数据。</p>
 */
@SpringBootTest
class DashboardStatsTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> typeIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();
    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser(String realName) {
        int s = SEQ.incrementAndGet();
        String username = "dash" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", realName);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createType(String name) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO activity_type(type_code, type_name) VALUES(?,?)", "dash_t" + s, name);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity_type WHERE type_name=?", Long.class, name);
        typeIds.add(id);
        return id;
    }

    private long createTag(String name) {
        int s = SEQ.incrementAndGet();
        String fullName = name + s;
        jdbcTemplate.update("INSERT INTO tag(tag_name, tag_type) VALUES(?,1)", fullName);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM tag WHERE tag_name=?", Long.class, fullName);
        tagIds.add(id);
        return id;
    }

    private String tagName(long tagId) {
        return jdbcTemplate.queryForObject("SELECT tag_name FROM tag WHERE id=?", String.class, tagId);
    }

    private long createActivity(long ownerId, long typeId, int status, int maxParticipants,
                                LocalDateTime createTime) {
        int s = SEQ.incrementAndGet();
        String name = "统计测试活动" + s;
        LocalDateTime start = createTime.plusDays(1);
        LocalDateTime end = createTime.plusDays(2);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id, create_time) "
                        + "VALUES(?,?,'统计测试','慈溪校区',?,?,NULL,?,?,?,?,?)",
                name, typeId, start.format(FMT), end.format(FMT), start.format(FMT),
                maxParticipants, status, ownerId, createTime.format(FMT));
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private long createStudent(long userId, long classId) {
        int s = SEQ.incrementAndGet();
        String studentNo = "DASH" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM student WHERE student_no=?", Long.class, studentNo);
        studentIds.add(id);
        return id;
    }

    private long createOrg(String majorName) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "dashm" + s, majorName);
        Long majorId = jdbcTemplate.queryForObject("SELECT id FROM major WHERE major_name=?", Long.class, majorName);
        majorIds.add(majorId);
        jdbcTemplate.update("INSERT INTO grade(major_id, grade_name) VALUES(?,?)", majorId, "统计测试年级");
        Long gradeId = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE major_id=? AND grade_name=?", Long.class, majorId, "统计测试年级");
        gradeIds.add(gradeId);
        jdbcTemplate.update("INSERT INTO student_class(grade_id, class_name) VALUES(?,?)", gradeId, "统计测试班级");
        Long classId = jdbcTemplate.queryForObject(
                "SELECT id FROM student_class WHERE grade_id=? AND class_name=?", Long.class, gradeId, "统计测试班级");
        classIds.add(classId);
        return classId;
    }

    private long register(long activityId, long studentId, int status, LocalDateTime createTime) {
        jdbcTemplate.update(
                "INSERT INTO registration(activity_id, student_id, status, create_time) VALUES(?,?,?,?)",
                activityId, studentId, status, createTime.format(FMT));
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

    private void addStudentTag(long studentId, long tagId) {
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("dash");
        loginUser.setRoles(List.of(role));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ---------- 清理 ----------

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update(
                    "DELETE FROM attendance WHERE registration_id IN (SELECT id FROM registration WHERE activity_id=?)",
                    aid);
        }
        for (long rid : registrationIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", rid);
        }
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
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
        for (long tid : tagIds) {
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tid);
        }
        for (long tid : typeIds) {
            jdbcTemplate.update("DELETE FROM activity_type WHERE id=?", tid);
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
        tagIds.clear();
        typeIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 用例 ----------

    @Test
    void ownerScopeStatisticsUseRealDatabaseAndExcludeCancelledActivities() {
        long ownerId = createUser("统计负责人A");
        long typeA = createType("统计类型A");
        long typeB = createType("统计类型B");
        LocalDateTime now = LocalDateTime.now();

        // 同一负责人的 7 个活动，覆盖全部状态：0 草稿 / 1 待审核 / 2 已发布 / 3 进行中 / 4 已结束 / 5 已取消 / 6 已归档
        createActivity(ownerId, typeA, 0, 0, now);
        createActivity(ownerId, typeA, 1, 0, now);
        long published = createActivity(ownerId, typeA, 2, 100, now);
        createActivity(ownerId, typeA, 3, 0, now);
        long ended = createActivity(ownerId, typeA, 4, 100, now);
        long cancelled = createActivity(ownerId, typeB, 5, 0, now);
        createActivity(ownerId, typeB, 6, 0, now);

        long classId = createOrg("统计测试专业");
        long student1 = createStudent(createUser("统计学生1"), classId);
        long student2 = createStudent(createUser("统计学生2"), classId);
        long student3 = createStudent(createUser("统计学生3"), classId);

        // 有效报名：published 2 人 + ended 1；已取消活动下的 status=1 记录保留但不计入当前指标
        long pubReg1 = register(published, student1, 1, now);
        register(published, student2, 1, now);
        register(ended, student1, 1, now);
        long cancelReg = register(cancelled, student1, 1, now);
        // 非有效报名：已取消 1 + 待确认 1
        register(published, student3, 0, now);
        register(ended, student2, 2, now);
        checkIn(pubReg1, ownerId, now);
        // 已取消活动下的签到记录必须保留，并仍计入真实签到数
        checkIn(cancelReg, ownerId, now);

        long tagA = createTag("统计兴趣A");
        long tagB = createTag("统计兴趣B");
        addStudentTag(student1, tagA);
        addStudentTag(student1, tagB);
        addStudentTag(student2, tagB);
        addStudentTag(student3, tagA);

        setAuth(ownerId, "ACTIVITY_OWNER");
        DashboardStatsVO stats = dashboardService.stats(null);

        assertEquals("MINE", stats.getScope());
        assertEquals(7L, stats.getTotalActivities(), "活动总数应包含全部状态");
        assertEquals(4L, stats.getPublishedActivities(), "已发布及之后 = 2/3/4/6，不含草稿、待审核、已取消");
        assertEquals(3L, stats.getCurrentRegistrations(), "当前有效报名 = status=1 且活动未取消");
        assertEquals(6L, stats.getHistoricalRegistrations(), "历史报名仍包含全部状态与已取消活动的原始记录");
        assertEquals(1L, stats.getCancelledRegistrations());
        assertEquals(1L, stats.getPendingRegistrations());
        assertEquals(2L, stats.getDistinctValidStudents(), "去重学生数同样排除已取消活动");
        assertEquals(2L, stats.getCheckedIn(), "签到记录不因活动取消而删除");
        assertEquals(200L, stats.getLimitedCapacity());
        assertEquals(1.5, stats.getRegistrationRate(), "报名率 = 有效报名 ÷ 未取消活动有限容量，不是转化率");
        assertEquals(66.7, stats.getAttendanceRate(), "签到率分母不含已取消活动下的有效报名");

        // 原始报名记录仍在库中，状态未被修改
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE id=? AND status=1", Long.class, cancelReg),
                "已取消活动的原始报名记录必须完整保留");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, cancelled),
                "已取消活动下 status=1 的原始记录仍然存在");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, cancelReg),
                "已取消活动下的签到记录必须保留");

        assertEquals(7, stats.getStatusDistribution().size());

        // 已发布口径的类型分布：A 有 已发布/进行中/已结束，B 有 已归档
        assertEquals(2, stats.getPublishedTypeDistribution().size());
        assertEquals(3L, valueOf(stats.getPublishedTypeDistribution(), "统计类型A"));
        assertEquals(1L, valueOf(stats.getPublishedTypeDistribution(), "统计类型B"));

        // 活动类型分布中的报名数同样排除已取消活动
        assertEquals(3L, typeValueOf(stats.getTypeDistribution(), "统计类型A"));
        assertEquals(0L, typeValueOf(stats.getTypeDistribution(), "统计类型B"),
                "已取消活动下的有效报名不计入类型报名数");

        // 报名人数排行：只含已发布及之后且有有效报名的活动，取消活动不上榜
        List<HotActivityVO> hotByReg = stats.getHotByRegistration();
        assertEquals(2, hotByReg.size());
        assertEquals(published, hotByReg.get(0).getActivityId());
        assertEquals(2L, hotByReg.get(0).getRegistrationCount());
        assertEquals(1L, hotByReg.get(0).getCheckedInCount());
        assertEquals(ended, hotByReg.get(1).getActivityId());
        assertEquals(1L, hotByReg.get(1).getRegistrationCount());
        assertTrue(hotByReg.stream().noneMatch(i -> i.getActivityId() == cancelled),
                "已取消活动不应进入热门活动排行");

        List<HotActivityVO> hotByCheckIn = stats.getHotByCheckIn();
        assertEquals(1, hotByCheckIn.size());
        assertEquals(1L, hotByCheckIn.get(0).getCheckedInCount());
        assertTrue(hotByCheckIn.get(0).getStatus() >= 2, "只统计已发布及之后的活动");

        // 专业/年级/班级：按去重学生人数（student3 只有已取消报名，不计入）
        assertEquals(2L, valueOf(stats.getMajorParticipation(), "统计测试专业"));
        assertEquals(2L, valueOf(stats.getGradeParticipation(), "统计测试年级"));
        assertEquals(2L, valueOf(stats.getClassParticipation(), "统计测试班级"));

        // 兴趣标签：持有人数 / 其中参与人数 / 有效报名人次
        Map<String, InterestTagVO> tags = new java.util.HashMap<>();
        for (InterestTagVO item : stats.getInterestTagAnalysis()) {
            tags.put(item.getName(), item);
        }
        InterestTagVO tagAItem = tags.get(tagName(tagA));
        assertEquals(2L, tagAItem.getStudentCount(), "标签 A 持有人：student1 + student3");
        assertEquals(1L, tagAItem.getParticipatingStudentCount(), "其中只有 student1 有有效报名");
        assertEquals(2L, tagAItem.getRegistrationCount(), "student1 在未取消活动中的 2 条有效报名（人次）");

        InterestTagVO tagBItem = tags.get(tagName(tagB));
        assertEquals(2L, tagBItem.getStudentCount());
        assertEquals(2L, tagBItem.getParticipatingStudentCount());
        assertEquals(3L, tagBItem.getRegistrationCount(), "student1 的 2 条 + student2 的 1 条");

        // 兴趣标签关联报名（原图表）同样只统计未取消活动
        assertEquals(2L, valueOf(stats.getInterestRegistration(), tagName(tagA)));
        assertEquals(3L, valueOf(stats.getInterestRegistration(), tagName(tagB)));

        // 学生报名排行：student3 只有已取消报名，不应上榜；student1 的有效报名为 2 条
        assertEquals(2L, stats.getStudentRanking().get(0).getValue());
        assertEquals(2, stats.getStudentRanking().size());
        assertTrue(stats.getStudentRanking().stream().noneMatch(i -> "统计学生3".equals(i.getName())));

        // 标签数量分布：1 个标签 2 人、2 个标签 1 人
        assertEquals(2L, valueOf(stats.getInterestTagCountDistribution(), "1"));
        assertEquals(1L, valueOf(stats.getInterestTagCountDistribution(), "2"));
    }

    @Test
    void cancelledActivityRawDataRetainedButExcludedFromCurrentMetrics() {
        long ownerId = createUser("统计取消口径负责人");
        long typeId = createType("统计取消口径类型");
        LocalDateTime now = LocalDateTime.now();
        long published = createActivity(ownerId, typeId, 2, 10, now);
        long cancelled = createActivity(ownerId, typeId, 5, 10, now);

        long classId = createOrg("统计取消口径专业");
        long student1 = createStudent(createUser("取消口径学生1"), classId);
        long student2 = createStudent(createUser("取消口径学生2"), classId);
        long reg1 = register(published, student1, 1, now);
        long reg2 = register(cancelled, student2, 1, now);
        checkIn(reg1, ownerId, now);
        checkIn(reg2, ownerId, now);

        long tag = createTag("取消口径兴趣");
        addStudentTag(student1, tag);
        addStudentTag(student2, tag);

        setAuth(ownerId, "ACTIVITY_OWNER");
        DashboardStatsVO stats = dashboardService.stats(null);

        assertEquals(1L, stats.getCurrentRegistrations(), "已取消活动的 status=1 报名不计入当前有效报名");
        assertEquals(2L, stats.getHistoricalRegistrations(), "历史报名仍包含已取消活动的原始记录");
        assertEquals(1L, stats.getDistinctValidStudents(), "去重学生数排除已取消活动");
        assertEquals(2L, stats.getCheckedIn(), "签到记录不因活动取消而删除");
        assertEquals(10L, stats.getLimitedCapacity(), "已取消活动的容量不进入报名率分母");
        assertEquals(10.0, stats.getRegistrationRate());
        // 真实签到保留 2 条，而当前有效报名只有 1 条，因此该比值可以超过 100%
        assertEquals(200.0, stats.getAttendanceRate());

        assertEquals(1L, valueOf(stats.getMajorParticipation(), "统计取消口径专业"));
        assertEquals(1L, valueOf(stats.getGradeParticipation(), "统计测试年级"));
        assertEquals(1L, valueOf(stats.getClassParticipation(), "统计测试班级"));

        InterestTagVO tagItem = stats.getInterestTagAnalysis().get(0);
        assertEquals(2L, tagItem.getStudentCount(), "标签持有人仍按真实选标签人数统计");
        assertEquals(1L, tagItem.getParticipatingStudentCount());
        assertEquals(1L, tagItem.getRegistrationCount());

        assertEquals(1, stats.getHotByRegistration().size());
        assertEquals(published, stats.getHotByRegistration().get(0).getActivityId());

        // 原始报名与签到数据完全保留，状态未被修改
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE id=? AND status=1", Long.class, reg2));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, reg2));
    }

    @Test
    void trendUsesYearWindowZeroFillAndCorrectTimeFields() {
        long ownerId = createUser("统计负责人B");
        long typeId = createType("统计类型C");
        LocalDateTime activityTime = LocalDateTime.of(2003, 3, 15, 10, 0);
        long activityId = createActivity(ownerId, typeId, 2, 0, activityTime);

        long classId = createOrg("统计专项专业");
        long studentId = createStudent(createUser("统计专项学生"), classId);
        register(activityId, studentId, 1, LocalDateTime.of(2003, 4, 20, 9, 0));
        long registrationId = registrationIds.get(0);
        checkIn(registrationId, ownerId, LocalDateTime.of(2003, 5, 6, 8, 0));

        setAuth(ownerId, "ACTIVITY_OWNER");
        DashboardStatsVO stats = dashboardService.stats(2003);

        assertEquals(2003, stats.getTrendYear());
        assertEquals(12, stats.getTrend().size(), "按年查询必须补齐 12 个月");
        assertEquals("2003-01", stats.getTrend().get(0).getMonth());
        assertEquals("2003-12", stats.getTrend().get(11).getMonth());
        for (TrendItemVO item : stats.getTrend()) {
            long expectedActivities = "2003-03".equals(item.getMonth()) ? 1L : 0L;
            long expectedRegistrations = "2003-04".equals(item.getMonth()) ? 1L : 0L;
            long expectedCheckIns = "2003-05".equals(item.getMonth()) ? 1L : 0L;
            assertEquals(expectedActivities, item.getActivityCount(), item.getMonth() + " 新增活动");
            assertEquals(expectedRegistrations, item.getRegistrationCount(), item.getMonth() + " 新增报名");
            assertEquals(expectedCheckIns, item.getCheckedInCount(), item.getMonth() + " 实际签到");
        }

        DashboardStatsVO nextYear = dashboardService.stats(2004);
        assertTrue(nextYear.getTrend().stream().allMatch(i -> i.getActivityCount() == 0L
                && i.getRegistrationCount() == 0L && i.getCheckedInCount() == 0L),
                "切换年份后应只统计该年份的数据并补零");
    }

    @Test
    void adminScopeSeesAtLeastOwnerScopeAndOwnerSeesOnlyOwnActivities() {
        long owner1 = createUser("统计负责人C1");
        long owner2 = createUser("统计负责人C2");
        long typeId = createType("统计类型D");
        LocalDateTime now = LocalDateTime.now();
        long activity1 = createActivity(owner1, typeId, 2, 0, now);
        long activity2 = createActivity(owner2, typeId, 2, 0, now);

        long classId = createOrg("统计隔离专业");
        long student1 = createStudent(createUser("统计隔离学生1"), classId);
        long student2 = createStudent(createUser("统计隔离学生2"), classId);
        register(activity1, student1, 1, now);
        register(activity2, student2, 1, now);

        setAuth(owner1, "ACTIVITY_OWNER");
        DashboardStatsVO ownerStats = dashboardService.stats(null);
        assertEquals(1L, ownerStats.getTotalActivities());
        assertEquals(1L, ownerStats.getCurrentRegistrations());
        assertEquals(1, ownerStats.getHotByRegistration().size());
        assertEquals(1L, ownerStats.getMajorParticipation().stream()
                .filter(i -> "统计隔离专业".equals(i.getName()))
                .mapToLong(NameValueVO::getValue).sum(), "负责人只能看到自己活动的参与数据");

        setAuth(owner1, "ADMIN");
        DashboardStatsVO adminStats = dashboardService.stats(null);
        assertTrue(adminStats.getTotalActivities() >= 2L, "管理员统计范围覆盖全部负责人");
        assertTrue(adminStats.getCurrentRegistrations() >= 2L);
    }

    @Test
    void invalidYearIsRejected() {
        long ownerId = createUser("统计负责人E");
        setAuth(ownerId, "ACTIVITY_OWNER");

        BusinessException low = assertThrows(BusinessException.class, () -> dashboardService.stats(1999));
        assertEquals("统计年份不合法，应为 2000~2100", low.getMessage());
        BusinessException high = assertThrows(BusinessException.class, () -> dashboardService.stats(2101));
        assertEquals("统计年份不合法，应为 2000~2100", high.getMessage());
    }

    private long valueOf(List<NameValueVO> items, String name) {
        return items.stream().filter(i -> name.equals(i.getName()))
                .map(NameValueVO::getValue).findFirst().orElse(0L);
    }

    private long typeValueOf(List<com.xingong.activitymanage.activity.vo.dashboard.TypeMetricVO> items,
                             String name) {
        return items.stream().filter(i -> name.equals(i.getName()))
                .map(com.xingong.activitymanage.activity.vo.dashboard.TypeMetricVO::getRegistrationCount)
                .findFirst().orElse(0L);
    }
}

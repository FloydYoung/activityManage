package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.vo.GrowthDimensionVO;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import com.xingong.activitymanage.system.service.StudentArchiveService;
import com.xingong.activitymanage.system.vo.StudentArchiveVO;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生综合档案：读取现有业务数据的真实性、空数据、账号异常与成长画像口径一致性。
 *
 * <p>夹具使用独立组织、用户、活动与 2003 年统计时间，结束后按外键顺序清理；
 * 不触碰 student1/2/3，也不修改任何现有学生数据。</p>
 */
@SpringBootTest
class StudentArchiveTest {

    private static final int TEST_YEAR = 2003;
    private static final int EMPTY_YEAR = 2004;
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private StudentArchiveService archiveService;

    @Autowired
    private GrowthProfileService growthProfileService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();
    private final List<Long> importIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "档案测试专业" + s;
        String gradeName = "档案测试年级" + s;
        String className = "档案测试班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "arc" + s, majorName);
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
        return classId;
    }

    private long createStudent(long classId, String username, String studentNo, int status, int mustChange,
                               boolean withStudentRole) {
        jdbcTemplate.update(
                "INSERT INTO sys_user(username, password, real_name, phone, status, must_change_password) "
                        + "VALUES(?,?,?,?,?,?)",
                username, "x", "档案测试学生" + studentNo, "1380000" + SEQ.incrementAndGet(), status, mustChange);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        if (withStudentRole) {
            Long roleId = jdbcTemplate.queryForObject(
                    "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
            jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", userId, roleId);
        }
        return studentId;
    }

    /** 返回 studentId；userId 通过 student 反查 */
    private long createNormalStudent(long classId, boolean withRole) {
        int s = SEQ.incrementAndGet();
        String no = "ARC" + s;
        return createStudent(classId, no, no, 1, 0, withRole);
    }

    private long createTag(String type, int tagType) {
        int s = SEQ.incrementAndGet();
        String name = "档案标签" + type + s;
        jdbcTemplate.update("INSERT INTO tag(tag_name, tag_type) VALUES(?,?)", name, tagType);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM tag WHERE tag_name=?", Long.class, name);
        tagIds.add(id);
        return id;
    }

    private void addTags(long studentId, long interestTagId, long skillTagId) {
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, interestTagId);
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, skillTagId);
    }

    private void createSchedule(long studentId) {
        String storageName = "archive-test-" + SEQ.incrementAndGet() + ".xlsx";
        jdbcTemplate.update(
                "INSERT INTO sys_file(original_name, storage_name, storage_path, uploader_id) VALUES(?,?,?,1)",
                "档案课表.xlsx", storageName, "upload/schedule");
        Long fileId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_file WHERE storage_name=?", Long.class, storageName);
        fileIds.add(fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_import(student_id, file_id, import_status, total_count, success_count, fail_count) "
                        + "VALUES(?,?,2,1,1,0)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject(
                "SELECT id FROM schedule_import WHERE student_id=? ORDER BY id DESC LIMIT 1", Long.class, studentId);
        importIds.add(importId);
        jdbcTemplate.update(
                "INSERT INTO schedule_course(import_id, course_name, teacher_name, weekday, "
                        + "start_section, end_section, start_week, end_week, week_type, classroom) "
                        + "VALUES(?,?,?,3,1,2,1,16,0,?)",
                importId, "档案测试课程", "档案老师", "教1-101");
    }

    /** 已导入但未解析出有效课程的课表批次 */
    private void createEmptyScheduleImport(long studentId) {
        String storageName = "archive-empty-" + SEQ.incrementAndGet() + ".xlsx";
        jdbcTemplate.update(
                "INSERT INTO sys_file(original_name, storage_name, storage_path, uploader_id) VALUES(?,?,?,1)",
                "档案空课表.xlsx", storageName, "upload/schedule");
        Long fileId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_file WHERE storage_name=?", Long.class, storageName);
        fileIds.add(fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_import(student_id, file_id, import_status, total_count, success_count, fail_count) "
                        + "VALUES(?,?,2,0,0,0)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject(
                "SELECT id FROM schedule_import WHERE student_id=? ORDER BY id DESC LIMIT 1", Long.class, studentId);
        importIds.add(importId);
    }

    private long volunteerTypeId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM activity_type WHERE type_code='VOLUNTEER'", Long.class);
    }

    private long createActivity(String name) {
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,'档案测试','测试地点',?,?,?,100,4,1)",
                name, volunteerTypeId(), TEST_YEAR + "-05-10 09:00:00", TEST_YEAR + "-05-10 11:00:00",
                TEST_YEAR + "-05-09 18:00:00");
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private long register(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
        registrationIds.add(id);
        return id;
    }

    private void checkIn(long registrationId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?,?,1)",
                registrationId, TEST_YEAR + "-05-10 09:15:00");
    }

    private void evaluate(long registrationId) {
        jdbcTemplate.update("INSERT INTO evaluation(registration_id, rating, content) VALUES(?,?,?)",
                registrationId, 4, "档案测试评价内容");
    }

    private void setStudentAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("archive-test");
        loginUser.setRoles(List.of("STUDENT"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        for (Long registrationId : registrationIds) {
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id=?", registrationId);
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", registrationId);
        }
        for (Long registrationId : registrationIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE id=?", registrationId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);
        }
        for (Long importId : importIds) {
            jdbcTemplate.update("DELETE FROM schedule_import WHERE id=?", importId);
        }
        for (Long fileId : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fileId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", studentId);
        }
        for (Long tagId : tagIds) {
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tagId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", studentId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", activityId);
        }
        for (Long classId : classIds) {
            jdbcTemplate.update("DELETE FROM student_class WHERE id=?", classId);
        }
        for (Long gradeId : gradeIds) {
            jdbcTemplate.update("DELETE FROM grade WHERE id=?", gradeId);
        }
        for (Long majorId : majorIds) {
            jdbcTemplate.update("DELETE FROM major WHERE id=?", majorId);
        }
        SecurityContextHolder.clearContext();
        majorIds.clear();
        gradeIds.clear();
        classIds.clear();
        userIds.clear();
        studentIds.clear();
        activityIds.clear();
        registrationIds.clear();
        importIds.clear();
        fileIds.clear();
        tagIds.clear();
    }

    // ---------- 测试 ----------

    @Test
    void 正常学生档案聚合标签课表活动评价与成长画像() {
        long classId = createOrg();
        long studentId = createNormalStudent(classId, true);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);

        long interestTag = createTag("兴趣", 1);
        long skillTag = createTag("技能", 2);
        addTags(studentId, interestTag, skillTag);
        createSchedule(studentId);

        String activityName = "档案测试活动" + SEQ.incrementAndGet();
        long activityId = createActivity(activityName);
        long registrationId = register(activityId, studentId, 1);
        checkIn(registrationId);
        evaluate(registrationId);

        StudentArchiveVO archive = archiveService.getProfile(studentId, TEST_YEAR);

        // 基本信息
        assertEquals(studentId, archive.getBasic().getId());
        assertEquals("档案测试学生" + noOf(studentId), archive.getBasic().getRealName());
        assertEquals(1, archive.getBasic().getUserStatus());
        assertEquals("正常", archive.getBasic().getUserStatusName());
        assertNotNull(archive.getBasic().getUserCreateTime());
        assertNotNull(archive.getBasic().getMajorName());
        assertNotNull(archive.getBasic().getGradeName());
        assertNotNull(archive.getBasic().getClassName());

        // 账号与学籍
        assertEquals(userId, archive.getAccount().getUserId());
        assertTrue(archive.getAccount().isStudentRole());
        assertTrue(archive.getAccount().isUsernameMatchesStudentNo());
        assertTrue(archive.getAccount().getAnomalies().isEmpty());
        assertFalse(archive.getAccount().isMustChangePassword());

        // 标签
        assertEquals(1, archive.getTags().getInterestTags().size());
        assertEquals(1, archive.getTags().getSkillTags().size());

        // 课表
        assertTrue(archive.getSchedule().isImported());
        assertEquals(1, archive.getSchedule().getCourseCount());
        assertEquals("档案测试课程", archive.getSchedule().getCourses().get(0).getCourseName());

        // 活动记录：报名、签到、评价都存在
        assertEquals(1, archive.getActivities().getTotal());
        assertEquals(activityName, archive.getActivities().getRows().get(0).getActivityName());
        assertEquals(1, archive.getActivities().getRows().get(0).getRegistrationStatus());
        assertEquals(Boolean.TRUE, archive.getActivities().getRows().get(0).getAttendanceStatus());
        assertEquals(Boolean.TRUE, archive.getActivities().getRows().get(0).getEvaluationStatus());
        assertEquals(4, archive.getActivities().getRows().get(0).getRating());

        // 评价记录
        assertEquals(1, archive.getEvaluations().getTotal());
        assertEquals(activityName, archive.getEvaluations().getRows().get(0).getActivityName());
        assertEquals(4, archive.getEvaluations().getRows().get(0).getRating());
        assertEquals("档案测试评价内容", archive.getEvaluations().getRows().get(0).getContent());

        // 成长画像与现有学生端接口口径一致
        setStudentAuth(userId);
        GrowthProfileVO studentView = growthProfileService.getProfile(TEST_YEAR);
        SecurityContextHolder.clearContext();
        GrowthProfileVO adminView = archive.getGrowth();
        assertEquals(studentView.getYear(), adminView.getYear());
        assertEquals(studentView.getTotalParticipatedActivities(), adminView.getTotalParticipatedActivities());
        assertEquals(studentView.getActivityTypeCount(), adminView.getActivityTypeCount());
        assertEquals(studentView.getDataStatus(), adminView.getDataStatus());
        assertEquals(studentView.getDimensions().size(), adminView.getDimensions().size());
        for (int i = 0; i < studentView.getDimensions().size(); i++) {
            GrowthDimensionVO expected = studentView.getDimensions().get(i);
            GrowthDimensionVO actual = adminView.getDimensions().get(i);
            assertEquals(expected.getCode(), actual.getCode());
            assertEquals(expected.isAvailable(), actual.isAvailable());
            assertEquals(expected.getScore(), actual.getScore());
        }
        // 年级平均也必须使用同一套口径
        assertEquals(studentView.getGradeAverage().isAvailable(), adminView.getGradeAverage().isAvailable());
        assertEquals(studentView.getGradeAverage().getSampleCount(), adminView.getGradeAverage().getSampleCount());
        assertEquals(studentView.getGradeAverage().getDimensions().size(),
                adminView.getGradeAverage().getDimensions().size());
        for (int i = 0; i < studentView.getGradeAverage().getDimensions().size(); i++) {
            assertEquals(studentView.getGradeAverage().getDimensions().get(i).getCode(),
                    adminView.getGradeAverage().getDimensions().get(i).getCode());
            assertEquals(studentView.getGradeAverage().getDimensions().get(i).getScore(),
                    adminView.getGradeAverage().getDimensions().get(i).getScore());
            assertEquals(studentView.getGradeAverage().getDimensions().get(i).getSampleCount(),
                    adminView.getGradeAverage().getDimensions().get(i).getSampleCount());
        }
    }

    @Test
    void 没有标签课表活动评价的学生返回空分区且成长画像明确为空() {
        long classId = createOrg();
        long studentId = createNormalStudent(classId, true);

        StudentArchiveVO archive = archiveService.getProfile(studentId, EMPTY_YEAR);

        assertTrue(archive.getTags().getInterestTags().isEmpty());
        assertTrue(archive.getTags().getSkillTags().isEmpty());
        assertFalse(archive.getSchedule().isImported());
        assertTrue(archive.getSchedule().getCourses().isEmpty());
        assertEquals(0, archive.getActivities().getTotal());
        assertTrue(archive.getActivities().getRows().isEmpty());
        assertEquals(0, archive.getEvaluations().getTotal());
        assertTrue(archive.getEvaluations().getRows().isEmpty());

        assertEquals("EMPTY", archive.getGrowth().getDataStatus());
        assertTrue(archive.getGrowth().getDimensions().stream()
                .allMatch(d -> !d.isAvailable() && d.getScore() == null));
    }

    @Test
    void 已导入但无有效课程时与从未导入区分() {
        long classId = createOrg();
        long studentId = createNormalStudent(classId, true);
        createEmptyScheduleImport(studentId);

        StudentArchiveVO archive = archiveService.getProfile(studentId, EMPTY_YEAR);

        assertTrue(archive.getSchedule().isImported());
        assertEquals(0, archive.getSchedule().getCourseCount());
        assertTrue(archive.getSchedule().getCourses().isEmpty());
    }

    @Test
    void 账号与学籍关联异常时明确返回异常状态且不修改数据() {
        long classId = createOrg();
        int s = SEQ.incrementAndGet();
        String studentNo = "ARC" + s;
        long studentId = createStudent(classId, "wrong-" + studentNo, studentNo, 0, 1, false);
        Long userId = jdbcTemplate.queryForObject("SELECT user_id FROM student WHERE id=?", Long.class, studentId);

        StudentArchiveVO archive = archiveService.getProfile(studentId, EMPTY_YEAR);

        assertFalse(archive.getAccount().isStudentRole());
        assertFalse(archive.getAccount().isUsernameMatchesStudentNo());
        assertTrue(archive.getAccount().isMustChangePassword());
        assertTrue(archive.getAccount().getAnomalies().contains("登录账号与学号不一致"));
        assertTrue(archive.getAccount().getAnomalies().contains("账号缺少学生角色"));
        assertEquals(0, archive.getBasic().getUserStatus());
        assertEquals("停用", archive.getBasic().getUserStatusName());

        // 只读：原始关联不被修复
        Integer roleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM global_builtin_assignment WHERE user_id=?", Integer.class, userId);
        assertEquals(0, roleCount);
        String username = jdbcTemplate.queryForObject(
                "SELECT username FROM sys_user WHERE id=?", String.class, userId);
        assertEquals("wrong-" + studentNo, username);
    }

    @Test
    void 学生不存在时返回业务异常() {
        assertThrows(BusinessException.class, () -> archiveService.getProfile(99999999L, TEST_YEAR));
        assertThrows(BusinessException.class, () -> archiveService.pageActivities(99999999L, new StudentActivityQuery()));
        assertThrows(BusinessException.class, () -> archiveService.pageEvaluations(99999999L, new PageQuery()));
    }

    @Test
    void 活动记录支持按活动状态类型与报名状态筛选() {
        long classId = createOrg();
        long studentId = createNormalStudent(classId, true);
        String name = "档案筛选活动" + SEQ.incrementAndGet();
        long activityId = createActivity(name);
        long registered = register(activityId, studentId, 1);
        checkIn(registered);

        StudentActivityQuery byType = new StudentActivityQuery();
        byType.setActivityTypeId(volunteerTypeId());
        byType.setPageNum(1);
        byType.setPageSize(10);
        assertEquals(1, archiveService.pageActivities(studentId, byType).getTotal());

        StudentActivityQuery byStatus = new StudentActivityQuery();
        byStatus.setActivityStatus(4);
        byStatus.setPageNum(1);
        byStatus.setPageSize(10);
        assertEquals(1, archiveService.pageActivities(studentId, byStatus).getTotal());

        StudentActivityQuery byRegistration = new StudentActivityQuery();
        byRegistration.setStatus(0);
        byRegistration.setPageNum(1);
        byRegistration.setPageSize(10);
        assertEquals(0, archiveService.pageActivities(studentId, byRegistration).getTotal());

        StudentActivityQuery otherType = new StudentActivityQuery();
        otherType.setActivityTypeId(1L);
        otherType.setPageNum(1);
        otherType.setPageSize(10);
        assertEquals(0, archiveService.pageActivities(studentId, otherType).getTotal());

        // 外部传入的 studentId 必须被路径学生覆盖，不能越权查询其他学生
        StudentActivityQuery forged = new StudentActivityQuery();
        forged.setStudentId(99999999L);
        forged.setPageNum(1);
        forged.setPageSize(10);
        assertEquals(1, archiveService.pageActivities(studentId, forged).getTotal());
    }

    private String noOf(long studentId) {
        return jdbcTemplate.queryForObject("SELECT student_no FROM student WHERE id=?", String.class, studentId);
    }
}

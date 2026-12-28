package com.xingong.activitymanage.notice.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.notice.dto.AnnouncementPreviewDTO;
import com.xingong.activitymanage.notice.dto.AnnouncementQuery;
import com.xingong.activitymanage.notice.dto.AnnouncementSaveDTO;
import com.xingong.activitymanage.notice.dto.NoticeQuery;
import com.xingong.activitymanage.notice.service.AnnouncementService;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.notice.vo.AnnouncementPreviewVO;
import com.xingong.activitymanage.notice.vo.AnnouncementVO;
import com.xingong.activitymanage.notice.vo.NoticeVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公告 CRUD、范围预览、发送事务/统计/权限与学生通知筛选。
 */
@SpringBootTest
class AnnouncementServiceTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private AnnouncementService announcementService;

    @Autowired
    private NoticeService noticeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> announcementIds = new ArrayList<>();

    private long studentRoleId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
    }

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "公告专业" + s;
        String gradeName = "公告年级" + s;
        String className = "公告班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "ann" + s, majorName);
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

    private long createStudent(long classId, String prefix, int status, boolean studentRole, boolean profile) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,?)",
                username, "x", prefix + "学生" + s, status);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        if (studentRole) {
            jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)",
                    userId, studentRoleId());
        }
        if (!profile) {
            return -userId;
        }
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, "ANN" + s, classId);
        Long studentId = jdbcTemplate.queryForObject(
                "SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        return studentId;
    }

    private AnnouncementSaveDTO draft(String title, String content, String scope, List<Long> ids) {
        AnnouncementSaveDTO dto = new AnnouncementSaveDTO();
        dto.setTitle(title);
        dto.setContent(content);
        dto.setTargetScope(scope);
        dto.setTargetIds(ids);
        return dto;
    }

    private AnnouncementPreviewDTO previewDto(String scope, List<Long> ids) {
        AnnouncementPreviewDTO dto = new AnnouncementPreviewDTO();
        dto.setTargetScope(scope);
        dto.setTargetIds(ids);
        return dto;
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("announcement-test");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        for (Long announcementId : announcementIds) {
            jdbcTemplate.update("DELETE FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                    announcementId);
            jdbcTemplate.update("DELETE FROM announcement WHERE id=?", announcementId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM sys_notice WHERE user_id=?", userId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", studentId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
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
        majorIds.clear();
        gradeIds.clear();
        classIds.clear();
        userIds.clear();
        studentIds.clear();
        announcementIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 公告草稿创建编辑删除与已发送不可修改() {
        long classId = createOrg();
        createStudent(classId, "annCrud", 1, true, true);
        setAuth(1L, "ADMIN");

        Long id = announcementService.create(draft("  标题  ", "  正文  ", "CLASS", List.of(classId)));
        announcementIds.add(id);
        AnnouncementVO detail = announcementService.detail(id);
        assertEquals("标题", detail.getTitle());
        assertEquals("正文", detail.getContent());
        assertEquals(0, detail.getStatus());
        assertEquals("班级：公告班级" + majorSuffix(classId), detail.getTargetDesc());

        announcementService.update(id, draft("新标题", "新正文", "CLASS", List.of(classId)));
        assertEquals("新标题", announcementService.detail(id).getTitle());

        announcementService.delete(id);
        assertThrows(BusinessException.class, () -> announcementService.detail(id));

        Long sentId = announcementService.create(draft("发送中", "正文", "CLASS", List.of(classId)));
        announcementIds.add(sentId);
        announcementService.send(sentId);
        assertThrows(BusinessException.class,
                () -> announcementService.update(sentId, draft("改", "改", "CLASS", List.of(classId))));
        assertThrows(BusinessException.class, () -> announcementService.delete(sentId));
    }

    private String majorSuffix(long classId) {
        return jdbcTemplate.queryForObject(
                "SELECT c.class_name FROM student_class c WHERE c.id=?", String.class, classId)
                .replace("公告班级", "");
    }

    @Test
    void 定向范围预览正确排除停用无角色无档案并去重() {
        long classA = createOrg();
        long classB = createOrg();
        long studentA = createStudent(classA, "annA", 1, true, true);
        long studentB = createStudent(classA, "annB", 1, true, true);
        createStudent(classA, "annDisabled", 0, true, true);
        createStudent(classA, "annNoRole", 1, false, true);
        createStudent(classA, "annNoProfile", 1, true, false);
        long studentD = createStudent(classB, "annD", 1, true, true);
        setAuth(1L, "ADMIN");

        AnnouncementPreviewVO byClass = announcementService.preview(previewDto("CLASS", List.of(classA)));
        assertEquals(2, byClass.getRecipientCount());
        assertEquals(2, byClass.getSamples().size());
        assertTrue(byClass.getSamples().stream().allMatch(s -> s.getStudentId().equals(studentA)
                || s.getStudentId().equals(studentB)));

        AnnouncementPreviewVO duplicate = announcementService.preview(
                previewDto("CLASS", List.of(classA, classA)));
        assertEquals(2, duplicate.getRecipientCount());

        AnnouncementPreviewVO byStudent = announcementService.preview(
                previewDto("STUDENT", List.of(studentA, studentD)));
        assertEquals(2, byStudent.getRecipientCount());
        assertEquals(0L, byStudent.getInvalidTargetIds().size());

        AnnouncementPreviewVO withInvalid = announcementService.preview(
                previewDto("CLASS", List.of(classA, 99999999L)));
        assertEquals(2, withInvalid.getRecipientCount());
        assertEquals(List.of(99999999L), withInvalid.getInvalidTargetIds());

        AnnouncementPreviewVO byMajor = announcementService.preview(
                previewDto("MAJOR", List.of(majorIdOf(classA), majorIdOf(classB))));
        assertEquals(3, byMajor.getRecipientCount());
        AnnouncementPreviewVO byGrade = announcementService.preview(
                previewDto("GRADE", List.of(gradeIdOf(classA))));
        assertEquals(2, byGrade.getRecipientCount());

        Long allExpected = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT u.id) FROM sys_user u "
                        + "INNER JOIN student s ON s.user_id=u.id "
                        + "INNER JOIN global_builtin_assignment ur ON ur.user_id=u.id "
                        + "INNER JOIN builtin_global_role r ON r.id=ur.role_id AND r.role_code='STUDENT' "
                        + "WHERE u.status=1", Long.class);
        assertEquals(allExpected.intValue(),
                announcementService.preview(previewDto("ALL", Collections.emptyList())).getRecipientCount());
    }

    private long majorIdOf(long classId) {
        return jdbcTemplate.queryForObject(
                "SELECT g.major_id FROM student_class c JOIN grade g ON g.id=c.grade_id WHERE c.id=?",
                Long.class, classId);
    }

    private long gradeIdOf(long classId) {
        return jdbcTemplate.queryForObject(
                "SELECT grade_id FROM student_class WHERE id=?", Long.class, classId);
    }

    @Test
    void 发送公告写入通知并统计已读未读() {
        long classId = createOrg();
        long studentA = createStudent(classId, "sendA", 1, true, true);
        createStudent(classId, "sendDisabled", 0, true, true);
        createStudent(classId, "sendNoRole", 1, false, true);
        setAuth(1L, "ADMIN");
        Long id = announcementService.create(draft("开学公告", "请按时返校", "CLASS", List.of(classId)));
        announcementIds.add(id);

        announcementService.send(id);

        AnnouncementVO detail = announcementService.detail(id);
        assertEquals(1, detail.getStatus());
        assertEquals(1, detail.getRecipientCount());
        assertEquals(1, detail.getStoredRecipientCount());
        assertEquals(0, detail.getReadCount());
        assertEquals(1, detail.getUnreadCount());
        assertNotNull(detail.getSentAt());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                Integer.class, id));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_id=? AND notice_type='ANNOUNCEMENT' "
                        + "AND title='开学公告' AND content='请按时返校' AND read_status=0",
                Integer.class, id));

        Long noticeId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?", Long.class, id);
        jdbcTemplate.update("UPDATE sys_notice SET read_status=1, read_time=NOW() WHERE id=?", noticeId);
        AnnouncementVO read = announcementService.detail(id);
        assertEquals(1, read.getReadCount());
        assertEquals(0, read.getUnreadCount());
        assertEquals(100.0, read.getReadRate());

        // 学生通知类型筛选与归属
        Long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentA);
        setAuth(userId, "STUDENT");
        NoticeQuery query = new NoticeQuery();
        query.setNoticeType("ANNOUNCEMENT");
        PageResult<NoticeVO> page = noticeService.page(query);
        assertEquals(1, page.getTotal());
        assertEquals("开学公告", page.getRows().get(0).getTitle());
        NoticeQuery all = new NoticeQuery();
        assertTrue(noticeService.page(all).getTotal() >= 1);
    }

    @Test
    void 无接收人时发送被拒绝且保持草稿() {
        long classId = createOrg();
        createStudent(classId, "emptyDisabled", 0, true, true);
        createStudent(classId, "emptyNoRole", 1, false, true);
        setAuth(1L, "ADMIN");
        Long id = announcementService.create(draft("空范围", "正文", "CLASS", List.of(classId)));
        announcementIds.add(id);

        assertThrows(BusinessException.class, () -> announcementService.send(id));
        assertEquals(0, announcementService.detail(id).getStatus());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                Integer.class, id));
    }

    @Test
    void 非管理员和非法范围及伪造sender被拒绝() {
        long classId = createOrg();
        createStudent(classId, "perm", 1, true, true);
        setAuth(1L, "ADMIN");
        Long id = announcementService.create(draft("权限", "正文", "CLASS", List.of(classId)));
        announcementIds.add(id);

        setAuth(2L, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("越权", "正文", "CLASS", List.of(classId))));
        assertThrows(BusinessException.class, () -> announcementService.page(new AnnouncementQuery()));
        assertThrows(BusinessException.class, () -> announcementService.send(id));

        setAuth(1L, "ADMIN");
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("非法范围", "正文", "OWNER", List.of(classId))));
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("无效ID", "正文", "CLASS", List.of(99999999L))));
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("ALL带ID", "正文", "ALL", List.of(classId))));
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("空范围", "正文", "CLASS", Collections.emptyList())));
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("超长", "a".repeat(991), "CLASS", List.of(classId))));
        assertThrows(BusinessException.class, () -> announcementService.create(
                draft("  ", "正文", "CLASS", List.of(classId))));
    }

    @Test
    void 公告分页状态与标题筛选() {
        long classId = createOrg();
        createStudent(classId, "list", 1, true, true);
        setAuth(1L, "ADMIN");
        Long draftId = announcementService.create(draft("分页草稿", "正文", "CLASS", List.of(classId)));
        announcementIds.add(draftId);
        Long sentId = announcementService.create(draft("分页已发", "正文", "CLASS", List.of(classId)));
        announcementIds.add(sentId);
        announcementService.send(sentId);

        AnnouncementQuery draftQuery = new AnnouncementQuery();
        draftQuery.setStatus(0);
        PageResult<AnnouncementVO> drafts = announcementService.page(draftQuery);
        assertTrue(drafts.getRows().stream().anyMatch(v -> v.getId().equals(draftId)));
        assertTrue(drafts.getRows().stream().noneMatch(v -> v.getId().equals(sentId)));

        AnnouncementQuery keyword = new AnnouncementQuery();
        keyword.setKeyword("分页已发");
        PageResult<AnnouncementVO> result = announcementService.page(keyword);
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getRows().get(0).getRecipientCount());
    }

    @Test
    void 并发发送同一公告只有一次成功() throws Exception {
        long classId = createOrg();
        createStudent(classId, "race", 1, true, true);
        setAuth(1L, "ADMIN");
        Long id = announcementService.create(draft("并发公告", "正文", "CLASS", List.of(classId)));
        announcementIds.add(id);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                try {
                    setAuth(1L, "ADMIN");
                    ready.countDown();
                    start.await();
                    announcementService.send(id);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    fail.incrementAndGet();
                } catch (Exception e) {
                    fail.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                    done.countDown();
                }
            });
        }
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(60, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, success.get());
        assertEquals(1, announcementService.detail(id).getRecipientCount());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                Integer.class, id));
    }
}

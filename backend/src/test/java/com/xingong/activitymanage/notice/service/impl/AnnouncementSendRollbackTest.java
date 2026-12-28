package com.xingong.activitymanage.notice.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.notice.dto.AnnouncementSaveDTO;
import com.xingong.activitymanage.notice.mapper.AnnouncementMapper;
import com.xingong.activitymanage.notice.mapper.NoticeMapper;
import com.xingong.activitymanage.notice.service.AnnouncementService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * 公告发送事务：通知批量写入失败 / 公告状态更新失败都必须整体回滚。
 */
@SpringBootTest
class AnnouncementSendRollbackTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private AnnouncementService announcementService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private NoticeMapper noticeMapper;

    @SpyBean
    private AnnouncementMapper announcementMapper;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> announcementIds = new ArrayList<>();

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "回滚专业" + s;
        String gradeName = "回滚年级" + s;
        String className = "回滚班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "anr" + s, majorName);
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

    private long createStudent(long classId) {
        int s = SEQ.incrementAndGet();
        String username = "annRollback" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "回滚学生");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", userId, roleId);
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, "ANR" + s, classId);
        Long studentId = jdbcTemplate.queryForObject(
                "SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        return studentId;
    }

    private void setAdminAuth() {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1L);
        loginUser.setUsername("admin");
        loginUser.setRoles(List.of("ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    private Long createDraft(long classId) {
        AnnouncementSaveDTO dto = new AnnouncementSaveDTO();
        dto.setTitle("回滚公告" + SEQ.incrementAndGet());
        dto.setContent("回滚正文");
        dto.setTargetScope("CLASS");
        dto.setTargetIds(List.of(classId));
        Long id = announcementService.create(dto);
        announcementIds.add(id);
        return id;
    }

    @AfterEach
    void cleanup() {
        reset(noticeMapper, announcementMapper);
        for (Long announcementId : announcementIds) {
            jdbcTemplate.update("DELETE FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                    announcementId);
            jdbcTemplate.update("DELETE FROM announcement WHERE id=?", announcementId);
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
    void 通知批量写入失败时公告保持草稿且无接收记录() {
        long classId = createOrg();
        createStudent(classId);
        setAdminAuth();
        Long id = createDraft(classId);

        doThrow(new RuntimeException("模拟通知批量写入失败"))
                .when(noticeMapper).insertAnnouncementBatch(anyLong(), anyList(), anyString(), anyString());

        assertThrows(RuntimeException.class, () -> announcementService.send(id));

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM announcement WHERE id=?", Integer.class, id));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT recipient_count FROM announcement WHERE id=?", Integer.class, id));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT sent_at FROM announcement WHERE id=?", java.time.LocalDateTime.class, id));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                Integer.class, id));
    }

    @Test
    void 公告状态更新失败时通知整体回滚() {
        long classId = createOrg();
        createStudent(classId);
        setAdminAuth();
        Long id = createDraft(classId);

        doReturn(0).when(announcementMapper).updateSent(anyLong(), anyInt(), any());

        assertThrows(BusinessException.class, () -> announcementService.send(id));

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM announcement WHERE id=?", Integer.class, id));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE biz_type='ANNOUNCEMENT' AND biz_id=?",
                Integer.class, id));
    }
}

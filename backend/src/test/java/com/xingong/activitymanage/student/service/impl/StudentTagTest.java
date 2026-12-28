package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.security.RoleCheckAspect;
import com.xingong.activitymanage.student.controller.StudentProfileController;
import com.xingong.activitymanage.student.controller.StudentTagController;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.StudentTagVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生标签自助维护测试（Phase 13-1）。
 */
@SpringBootTest
class StudentTagTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private StudentTagService studentTagService;

    @Autowired
    private RoleCheckAspect roleCheckAspect;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p13tag" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P13标签测试学生");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P13T" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private Long firstTagId(int tagType) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM tag WHERE tag_type=? ORDER BY id LIMIT 1", Long.class, tagType);
    }

    private List<Long> tagIds(int tagType, int limit) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM tag WHERE tag_type=? ORDER BY id LIMIT " + limit, Long.class, tagType);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p13tag");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void cleanup() {
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        studentIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 1. 获取自己的标签 ----------

    @Test
    void 获取自己的标签() {
        long userId = createUser();
        long studentId = createStudent(userId);
        Long interestId = firstTagId(TagType.INTEREST);
        Long skillId = firstTagId(TagType.SKILL);
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?),(?,?)",
                studentId, interestId, studentId, skillId);

        setAuth(userId, "STUDENT");
        StudentTagVO vo = studentTagService.getMyTags();

        assertEquals(1, vo.getInterestTags().size());
        assertEquals(1, vo.getSkillTags().size());
        assertEquals(interestId, vo.getInterestTags().get(0).getId());
        assertEquals(TagType.INTEREST, vo.getInterestTags().get(0).getTagType());
        assertEquals(skillId, vo.getSkillTags().get(0).getId());
        assertEquals(TagType.SKILL, vo.getSkillTags().get(0).getTagType());
    }

    @Test
    void 获取自己的标签_无标签返回空数组() {
        long userId = createUser();
        createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagVO vo = studentTagService.getMyTags();

        assertNotNull(vo.getInterestTags());
        assertNotNull(vo.getSkillTags());
        assertTrue(vo.getInterestTags().isEmpty());
        assertTrue(vo.getSkillTags().isEmpty());
    }

    // ---------- 2/3/4. 更新标签 ----------

    @Test
    void 更新兴趣标签() {
        long userId = createUser();
        long studentId = createStudent(userId);
        List<Long> interests = tagIds(TagType.INTEREST, 2);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(interests);
        studentTagService.updateMyTags(dto);

        StudentTagVO vo = studentTagService.getMyTags();
        assertEquals(2, vo.getInterestTags().size());
        assertTrue(vo.getSkillTags().isEmpty(), "未传技能标签不应产生技能关系");
        assertEquals(2, countRelations(studentId, TagType.INTEREST));
    }

    @Test
    void 更新技能标签() {
        long userId = createUser();
        long studentId = createStudent(userId);
        List<Long> skills = tagIds(TagType.SKILL, 2);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setSkillTagIds(skills);
        studentTagService.updateMyTags(dto);

        StudentTagVO vo = studentTagService.getMyTags();
        assertEquals(2, vo.getSkillTags().size());
        assertTrue(vo.getInterestTags().isEmpty());
        assertEquals(2, countRelations(studentId, TagType.SKILL));
    }

    @Test
    void 同时更新两类标签() {
        long userId = createUser();
        long studentId = createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(tagIds(TagType.INTEREST, 2));
        dto.setSkillTagIds(tagIds(TagType.SKILL, 3));
        studentTagService.updateMyTags(dto);

        StudentTagVO vo = studentTagService.getMyTags();
        assertEquals(2, vo.getInterestTags().size());
        assertEquals(3, vo.getSkillTags().size());
        assertEquals(2, countRelations(studentId, TagType.INTEREST));
        assertEquals(3, countRelations(studentId, TagType.SKILL));
    }

    @Test
    void 更新为覆盖式_旧标签被替换() {
        long userId = createUser();
        long studentId = createStudent(userId);
        List<Long> all = tagIds(TagType.INTEREST, 3);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO first = new StudentTagUpdateDTO();
        first.setInterestTagIds(all);
        studentTagService.updateMyTags(first);

        StudentTagUpdateDTO second = new StudentTagUpdateDTO();
        second.setInterestTagIds(List.of(all.get(2)));
        studentTagService.updateMyTags(second);

        StudentTagVO vo = studentTagService.getMyTags();
        assertEquals(1, vo.getInterestTags().size());
        assertEquals(all.get(2), vo.getInterestTags().get(0).getId());
        assertEquals(1, countRelations(studentId, TagType.INTEREST));
    }

    @Test
    void 重复标签不会产生重复关系() {
        long userId = createUser();
        long studentId = createStudent(userId);
        Long interestId = firstTagId(TagType.INTEREST);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(List.of(interestId, interestId, interestId));
        studentTagService.updateMyTags(dto);

        assertEquals(1, countRelations(studentId, TagType.INTEREST));
    }

    @Test
    void 传空集合清空本人标签() {
        long userId = createUser();
        long studentId = createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(tagIds(TagType.INTEREST, 2));
        dto.setSkillTagIds(tagIds(TagType.SKILL, 2));
        studentTagService.updateMyTags(dto);

        studentTagService.updateMyTags(new StudentTagUpdateDTO());
        assertEquals(0, countRelations(studentId, TagType.INTEREST));
        assertEquals(0, countRelations(studentId, TagType.SKILL));
    }

    // ---------- 5. 非法标签类型 ----------

    @Test
    void 兴趣标签写入技能分组_应拒绝() {
        long userId = createUser();
        long studentId = createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setSkillTagIds(List.of(firstTagId(TagType.INTEREST)));
        BusinessException ex = assertThrows(BusinessException.class, () -> studentTagService.updateMyTags(dto));
        assertTrue(ex.getMessage().contains("技能标签"));
        assertEquals(0, countRelations(studentId, TagType.SKILL));
    }

    @Test
    void 技能标签写入兴趣分组_应拒绝() {
        long userId = createUser();
        long studentId = createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(List.of(firstTagId(TagType.SKILL)));
        BusinessException ex = assertThrows(BusinessException.class, () -> studentTagService.updateMyTags(dto));
        assertTrue(ex.getMessage().contains("兴趣标签"));
        assertEquals(0, countRelations(studentId, TagType.INTEREST));
    }

    @Test
    void 一类非法时另一类不被写入() {
        long userId = createUser();
        long studentId = createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(tagIds(TagType.INTEREST, 1));
        dto.setSkillTagIds(List.of(999999L));
        assertThrows(BusinessException.class, () -> studentTagService.updateMyTags(dto));

        assertEquals(0, countRelations(studentId, TagType.INTEREST), "另一类不得被单独写入");
    }

    // ---------- 6. 不存在标签 ----------

    @Test
    void 标签不存在_应报业务异常() {
        long userId = createUser();
        createStudent(userId);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO dto = new StudentTagUpdateDTO();
        dto.setInterestTagIds(List.of(999999L));
        BusinessException ex = assertThrows(BusinessException.class, () -> studentTagService.updateMyTags(dto));
        assertTrue(ex.getMessage().contains("无效"));
    }

    // ---------- 7. 未登录 ----------

    @Test
    void 未登录_拒绝访问() throws Exception {
        SecurityContextHolder.clearContext();
        // 接口层：先被角色切面拦下
        BusinessException ex = assertThrows(BusinessException.class, () -> roleCheckAspect.checkRole(
                annotationOf(StudentTagController.class, "getMyTags")));
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), ex.getCode());
    }

    @Test
    void 未登录_服务层无法解析学生() {
        SecurityContextHolder.clearContext();
        BusinessException ex = assertThrows(BusinessException.class, () -> studentTagService.getMyTags());
        assertTrue(ex.getMessage().contains("学生信息不存在"));
    }

    // ---------- 8. 非 STUDENT 权限 ----------

    @Test
    void 非学生角色_拒绝访问() throws Exception {
        long ownerUserId = createUser();
        setAuth(ownerUserId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class, () -> roleCheckAspect.checkRole(
                annotationOf(StudentTagController.class, "getMyTags")));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 非学生角色_无法更新本人标签() throws Exception {
        long ownerUserId = createUser();
        setAuth(ownerUserId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class, () -> roleCheckAspect.checkRole(
                annotationOf(StudentTagController.class, "updateMyTags", StudentTagUpdateDTO.class)));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 画像接口_同样仅限学生() throws Exception {
        long ownerUserId = createUser();
        setAuth(ownerUserId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class, () -> roleCheckAspect.checkRole(
                annotationOf(StudentProfileController.class, "getMyProfile")));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 学生角色_允许访问() throws Exception {
        long userId = createUser();
        setAuth(userId, "STUDENT");
        roleCheckAspect.checkRole(annotationOf(StudentTagController.class, "getMyTags"));
    }

    // ---------- 工具 ----------

    private long countRelations(long studentId, int tagType) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag st INNER JOIN tag t ON t.id = st.tag_id "
                        + "WHERE st.student_id=? AND t.tag_type=?", Long.class, studentId, tagType);
        return count == null ? 0 : count;
    }

    private com.xingong.activitymanage.common.annotation.RequiresRole annotationOf(
            Class<?> clazz, String methodName, Class<?>... paramTypes) throws NoSuchMethodException {
        Method method = clazz.getMethod(methodName, paramTypes);
        com.xingong.activitymanage.common.annotation.RequiresRole annotation =
                method.getAnnotation(com.xingong.activitymanage.common.annotation.RequiresRole.class);
        assertNotNull(annotation, methodName + " 必须标注 @RequiresRole");
        return annotation;
    }
}

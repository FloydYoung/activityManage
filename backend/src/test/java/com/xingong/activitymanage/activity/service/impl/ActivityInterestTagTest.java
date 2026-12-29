package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动兴趣标签关联：与技能条件、学生个人标签严格隔离。
 */
@SpringBootTest
class ActivityInterestTagTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private ActivityService activityService;

    @Autowired
    private TagAdminService tagAdminService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p19acttag" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P19活动标签测试");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createTag(String name, int tagType, int status, int reviewStatus) {
        jdbcTemplate.update(
                "INSERT INTO tag(tag_name, tag_type, category_id, status, review_status) VALUES(?,?,?,?,?)",
                name, tagType, tagType == 1 ? 1L : 10L, status, reviewStatus);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM tag WHERE tag_name=? AND tag_type=?",
                Long.class, name, tagType);
        tagIds.add(id);
        return id;
    }

    private void setAuth(long userId) {
        setAuth(userId, "ACTIVITY_OWNER");
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p19acttag");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private ActivityCreateDTO createDTO(String name, List<Long> interestTagIds) {
        LocalDateTime start = LocalDateTime.now().plusDays(5).withNano(0);
        ActivityCreateDTO dto = new ActivityCreateDTO();
        dto.setActivityName(name);
        dto.setTypeId(1L);
        dto.setDescription("测试活动");
        dto.setLocation("慈溪校区");
        dto.setStartTime(start);
        dto.setEndTime(start.plusHours(2));
        dto.setSignupStartTime(start.minusDays(2));
        dto.setSignupEndTime(start.minusMinutes(30));
        dto.setMaxParticipants(50);
        dto.setInterestTagIds(interestTagIds);
        return dto;
    }

    private ActivityUpdateDTO updateDTO(String name, List<Long> interestTagIds) {
        LocalDateTime start = LocalDateTime.now().plusDays(6).withNano(0);
        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setActivityName(name);
        dto.setTypeId(1L);
        dto.setDescription("更新后的活动");
        dto.setLocation("慈溪校区");
        dto.setStartTime(start);
        dto.setEndTime(start.plusHours(2));
        dto.setSignupStartTime(start.minusDays(2));
        dto.setSignupEndTime(start.minusMinutes(30));
        dto.setMaxParticipants(60);
        dto.setInterestTagIds(interestTagIds);
        return dto;
    }

    private long countRelation(long activityId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_interest_tag WHERE activity_id=?", Long.class, activityId);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_interest_tag WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long tagId : tagIds) {
            jdbcTemplate.update("DELETE FROM activity_interest_tag WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tagId);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        tagIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 创建活动保存兴趣标签_不写技能条件与学生标签() {
        long userId = createUser();
        setAuth(userId);
        long tagId = createTag("P19兴趣标签" + SEQ.incrementAndGet(), 1, 1, 1);
        long beforeSkill = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='SKILL'", Long.class);
        long beforeStudentTag = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_tag", Long.class);

        String name = "P19活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of(tagId)));
        activityIds.add(activityId);

        assertEquals(1L, countRelation(activityId));
        ActivityDetailVO detail = activityService.getDetail(activityId);
        assertEquals(1, detail.getInterestTags().size());
        assertEquals(tagId, detail.getInterestTags().get(0).getId());
        assertEquals(beforeSkill, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='SKILL'", Long.class),
                "兴趣标签不得写入活动技能条件");
        assertEquals(beforeStudentTag, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag", Long.class),
                "活动兴趣标签不得写入学生个人标签");
    }

    @Test
    void 技能标签或未审核标签不能作为活动兴趣标签() {
        long userId = createUser();
        setAuth(userId);
        long skillTagId = createTag("P19技能标签" + SEQ.incrementAndGet(), 2, 1, 1);
        long pendingTagId = createTag("P19待审核标签" + SEQ.incrementAndGet(), 1, 0, 0);

        String skillName = "P19错误技能活动" + SEQ.incrementAndGet();
        BusinessException typeError = assertThrows(BusinessException.class,
                () -> activityService.create(createDTO(skillName, List.of(skillTagId))));
        assertTrue(typeError.getMessage().contains("活动兴趣标签"));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity WHERE activity_name=?", Long.class, skillName));

        String pendingName = "P19待审核活动" + SEQ.incrementAndGet();
        BusinessException pendingError = assertThrows(BusinessException.class,
                () -> activityService.create(createDTO(pendingName, List.of(pendingTagId))));
        assertTrue(pendingError.getMessage().contains("未审核或已停用"));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity WHERE activity_name=?", Long.class, pendingName));
    }

    @Test
    void 草稿编辑覆盖与清空兴趣标签() {
        long userId = createUser();
        setAuth(userId);
        long tag1 = createTag("P19兴趣一" + SEQ.incrementAndGet(), 1, 1, 1);
        long tag2 = createTag("P19兴趣二" + SEQ.incrementAndGet(), 1, 1, 1);
        String name = "P19编辑活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of(tag1)));
        activityIds.add(activityId);

        activityService.update(activityId, updateDTO(name, List.of(tag2)));
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT tag_id FROM activity_interest_tag WHERE activity_id=? ORDER BY tag_id",
                Long.class, activityId);
        assertEquals(List.of(tag2), ids);

        activityService.update(activityId, updateDTO(name, List.of()));
        assertEquals(0L, countRelation(activityId), "空数组应清空活动兴趣标签");
    }

    @Test
    void 活动兴趣引用阻止删除标签_删除活动后可删除() {
        long userId = createUser();
        setAuth(userId);
        long tagId = createTag("P19引用保护" + SEQ.incrementAndGet(), 1, 1, 1);
        String name = "P19引用活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of(tagId)));
        activityIds.add(activityId);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tagAdminService.delete(tagId));
        assertTrue(ex.getMessage().contains("活动兴趣"));

        activityService.delete(activityId);
        tagAdminService.delete(tagId);
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE id=?", Long.class, tagId));
    }

    @Test
    void 补全接口_只更新兴趣标签且不改活动字段与状态() {
        long userId = createUser();
        setAuth(userId);
        long tag1 = createTag("P19补全一" + SEQ.incrementAndGet(), 1, 1, 1);
        long tag2 = createTag("P19补全二" + SEQ.incrementAndGet(), 1, 1, 1);
        String name = "P19补全活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of()));
        activityIds.add(activityId);
        // 模拟非草稿存量活动：补全入口不依赖也不会改变活动状态
        jdbcTemplate.update("UPDATE activity SET status=2 WHERE id=?", activityId);

        String beforeDescription = jdbcTemplate.queryForObject(
                "SELECT description FROM activity WHERE id=?", String.class, activityId);
        long beforeSkill = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='SKILL'", Long.class);
        long beforeStudentTag = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_tag", Long.class);

        // 重复 ID 只保留一条关联
        activityService.updateInterestTags(activityId, List.of(tag1, tag1, tag2));

        assertEquals(2L, countRelation(activityId));
        assertEquals(2, activityService.getDetail(activityId).getInterestTags().size());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(name, jdbcTemplate.queryForObject(
                "SELECT activity_name FROM activity WHERE id=?", String.class, activityId));
        assertEquals(beforeDescription, jdbcTemplate.queryForObject(
                "SELECT description FROM activity WHERE id=?", String.class, activityId));
        assertEquals(beforeSkill, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='SKILL'", Long.class));
        assertEquals(beforeStudentTag, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag", Long.class));
    }

    @Test
    void 补全接口_拒绝技能待审核驳回停用标签() {
        long userId = createUser();
        setAuth(userId);
        long skillTag = createTag("P19补全技能" + SEQ.incrementAndGet(), 2, 1, 1);
        long pendingTag = createTag("P19补全待审" + SEQ.incrementAndGet(), 1, 0, 0);
        long rejectedTag = createTag("P19补全驳回" + SEQ.incrementAndGet(), 1, 0, 2);
        long disabledTag = createTag("P19补全停用" + SEQ.incrementAndGet(), 1, 0, 1);
        String name = "P19补全校验活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of()));
        activityIds.add(activityId);

        assertThrows(BusinessException.class,
                () -> activityService.updateInterestTags(activityId, List.of(skillTag)));
        assertThrows(BusinessException.class,
                () -> activityService.updateInterestTags(activityId, List.of(pendingTag)));
        assertThrows(BusinessException.class,
                () -> activityService.updateInterestTags(activityId, List.of(rejectedTag)));
        assertThrows(BusinessException.class,
                () -> activityService.updateInterestTags(activityId, List.of(disabledTag)));
        assertEquals(0L, countRelation(activityId), "校验失败时不得写入关联");
    }

    @Test
    void 补全接口_负责人只能操作本人活动_管理员可操作全部() {
        long ownerA = createUser();
        long ownerB = createUser();
        long tagId = createTag("P19补全归属" + SEQ.incrementAndGet(), 1, 1, 1);
        setAuth(ownerA);
        String name = "P19补全归属活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of()));
        activityIds.add(activityId);

        setAuth(ownerB);
        BusinessException denied = assertThrows(BusinessException.class,
                () -> activityService.updateInterestTags(activityId, List.of(tagId)));
        assertEquals(com.xingong.activitymanage.common.result.ResultCode.FORBIDDEN.getCode(),
                denied.getCode());
        assertEquals(0L, countRelation(activityId));

        setAuth(ownerB, "ADMIN");
        activityService.updateInterestTags(activityId, List.of(tagId));
        assertEquals(1L, countRelation(activityId));
    }

    @Test
    void 删除草稿活动同步删除兴趣标签关联() {
        long userId = createUser();
        setAuth(userId);
        long tagId = createTag("P19删除兴趣" + SEQ.incrementAndGet(), 1, 1, 1);
        String name = "P19删除活动" + SEQ.incrementAndGet();
        Long activityId = activityService.create(createDTO(name, List.of(tagId)));
        activityIds.add(activityId);
        assertEquals(1L, countRelation(activityId));

        activityService.delete(activityId);
        assertEquals(0L, countRelation(activityId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity WHERE id=?", Long.class, activityId));
    }
}

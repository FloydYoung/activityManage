package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动报名条件详情测试。
 *
 * <p>回归保护：活动详情必须同时返回条件的 ID 与名称。名称若缺，前端只能拿 ID 去调
 * 专业/年级/班级字典接口反查，而这三个接口仅 ADMIN 可用 —— 学生打开活动详情会被 403
 * 打断，导致整页数据加载失败（P0）。</p>
 */
@SpringBootTest
class ActivityConditionTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityService activityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p13ac" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P13条件测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P13条件活动" + s;
        String start = LocalDateTime.now().plusDays(3).format(FMT);
        String end = LocalDateTime.now().plusDays(3).plusHours(2).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,NULL,?,100,2,?)",
                name, start, end, start, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private void addMajorCondition(long activityId, long majorId) {
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, major_id) VALUES(?,?)",
                activityId, majorId);
    }

    private void addSkillCondition(long activityId, long tagId) {
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, tag_id) VALUES(?,?)",
                activityId, tagId);
    }

    private Long firstId(String sql) {
        return jdbcTemplate.queryForObject(sql, Long.class);
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p13ac");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ---------- 清理 ----------

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 用例 ----------

    @Test
    void 活动详情_报名条件同时返回ID与名称() {
        long creatorId = createUser();
        long activityId = createActivity(creatorId);

        Long majorId = firstId("SELECT id FROM major ORDER BY id LIMIT 1");
        Long tagId = firstId("SELECT id FROM tag WHERE tag_type=2 ORDER BY id LIMIT 1");
        assertNotNull(majorId, "前置数据：major 表应有数据");
        assertNotNull(tagId, "前置数据：tag 表应有技能标签");

        addMajorCondition(activityId, majorId);
        addSkillCondition(activityId, tagId);

        ActivityDetailVO detail = activityService.getDetail(activityId);
        ActivityConditionVO conditions = detail.getConditions();
        assertNotNull(conditions, "详情应包含报名条件");

        // ID 保留（条件编辑页回填依赖）
        assertEquals(List.of(majorId), conditions.getMajorIds());
        assertEquals(List.of(tagId), conditions.getSkillIds());

        // 名称同时返回（详情页展示依赖，学生无需再调 ADMIN 专属字典接口）
        assertEquals(1, conditions.getMajorNames().size());
        assertEquals(1, conditions.getSkillNames().size());
        assertTrue(conditions.getMajorNames().get(0) != null && !conditions.getMajorNames().get(0).isBlank(),
                "专业名称不应为空");
        assertTrue(conditions.getSkillNames().get(0) != null && !conditions.getSkillNames().get(0).isBlank(),
                "技能名称不应为空");
    }

    @Test
    void 活动详情_无报名条件时名称返回空集合不报错() {
        long creatorId = createUser();
        long activityId = createActivity(creatorId);

        ActivityDetailVO detail = activityService.getDetail(activityId);
        ActivityConditionVO conditions = detail.getConditions();

        assertNotNull(conditions);
        // 未配置条件：ID 与名称均为空，前端展示"不限制"
        assertTrue(conditions.getMajorNames() == null || conditions.getMajorNames().isEmpty());
        assertTrue(conditions.getGradeNames() == null || conditions.getGradeNames().isEmpty());
        assertTrue(conditions.getClassNames() == null || conditions.getClassNames().isEmpty());
        assertTrue(conditions.getSkillNames() == null || conditions.getSkillNames().isEmpty());
    }

    @Test
    void 学生身份_可读取活动详情条件名称() {
        long creatorId = createUser();
        long studentUserId = createUser();
        long activityId = createActivity(creatorId);

        Long majorId = firstId("SELECT id FROM major ORDER BY id LIMIT 1");
        addMajorCondition(activityId, majorId);

        // 学生身份读取详情：这正是此前被 403 打断的路径
        setAuth(studentUserId);
        ActivityDetailVO detail = activityService.getDetail(activityId);

        assertNotNull(detail);
        assertEquals(1, detail.getConditions().getMajorNames().size());
    }
}

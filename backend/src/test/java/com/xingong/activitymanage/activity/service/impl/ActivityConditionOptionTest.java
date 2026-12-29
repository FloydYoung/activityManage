package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.controller.ActivityController;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.security.RoleCheckAspect;
import com.xingong.activitymanage.system.vo.ClassVO;
import com.xingong.activitymanage.system.vo.GradeVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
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

/**
 * 活动条件配置页字典与权限测试（Phase 14-1）。
 *
 * <p>回归保护：条件配置页原先调用 /api/system/major|grade|class 三个 ADMIN-only 字典接口取
 * 下拉选项，负责人打开自己的活动条件配置页会拿到 403、下拉全空。现改为由
 * GET /api/activity/condition/options 下发字典，组织管理接口的 ADMIN 边界保持不变。</p>
 */
@SpringBootTest
class ActivityConditionOptionTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityService activityService;

    @Autowired
    private RoleCheckAspect roleCheckAspect;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p14opt" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P14条件字典测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    /** 草稿状态活动（条件配置仅草稿可写） */
    private long createDraftActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P14条件字典活动" + s;
        String start = LocalDateTime.now().plusDays(3).format(FMT);
        String end = LocalDateTime.now().plusDays(3).plusHours(2).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,NULL,?,100,?,?)",
                name, start, end, start, ActivityStatus.DRAFT, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private Long firstId(String sql) {
        return jdbcTemplate.queryForObject(sql, Long.class);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p14opt");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private RequiresRole annotationOf(String methodName, Class<?>... paramTypes) throws NoSuchMethodException {
        Method method = ActivityController.class.getMethod(methodName, paramTypes);
        RequiresRole annotation = method.getAnnotation(RequiresRole.class);
        assertNotNull(annotation, methodName + " 必须标注 @RequiresRole");
        return annotation;
    }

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

    // ---------- 1. 字典内容 ----------

    @Test
    void 条件字典_返回专业年级班级与技能标签() {
        ActivityConditionOptionVO options = activityService.getConditionOptions();

        assertNotNull(options);
        assertFalse(options.getMajors().isEmpty(), "专业字典不应为空");
        assertFalse(options.getGrades().isEmpty(), "年级字典不应为空");
        assertFalse(options.getClasses().isEmpty(), "班级字典不应为空");
        assertFalse(options.getSkillTags().isEmpty(), "技能标签字典不应为空");
    }

    @Test
    void 条件字典_技能项仅包含技能标签() {
        ActivityConditionOptionVO options = activityService.getConditionOptions();

        for (TagVO tag : options.getSkillTags()) {
            assertEquals(TagType.SKILL, tag.getTagType(), "条件配置的技能下拉不能混入兴趣标签");
        }
    }

    @Test
    void 条件字典_年级与班级带父级ID供级联筛选() {
        ActivityConditionOptionVO options = activityService.getConditionOptions();

        for (GradeVO grade : options.getGrades()) {
            assertNotNull(grade.getMajorId(), "年级必须带 majorId，否则专业→年级级联失效");
        }
        for (ClassVO clazz : options.getClasses()) {
            assertNotNull(clazz.getGradeId(), "班级必须带 gradeId，否则年级→班级级联失效");
        }
    }

    // ---------- 2. 接口权限矩阵 ----------

    @Test
    void 条件字典接口_负责人允许() throws Exception {
        long ownerId = createUser();
        setAuth(ownerId, "ACTIVITY_OWNER");
        roleCheckAspect.checkRole(annotationOf("conditionOptions"));
    }

    @Test
    void 条件字典接口_管理员允许() throws Exception {
        long adminId = createUser();
        setAuth(adminId, "ADMIN");
        roleCheckAspect.checkRole(annotationOf("conditionOptions"));
    }

    @Test
    void 条件字典接口_学生被拒403() throws Exception {
        long studentId = createUser();
        setAuth(studentId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> roleCheckAspect.checkRole(annotationOf("conditionOptions")));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 条件字典接口_未登录401() throws Exception {
        SecurityContextHolder.clearContext();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> roleCheckAspect.checkRole(annotationOf("conditionOptions")));
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), ex.getCode());
    }

    @Test
    void 组织管理字典接口_修复后仍为ADMIN专属() throws Exception {
        // 修复不能以放开组织管理接口权限为代价：
        // 负责人仍不能直接调用 /api/system/major|grade|class/list
        long ownerId = createUser();
        setAuth(ownerId, "ACTIVITY_OWNER");

        List<Method> dictListMethods = List.of(
                com.xingong.activitymanage.system.controller.MajorController.class.getMethod("list"),
                com.xingong.activitymanage.system.controller.GradeController.class.getMethod("list", Long.class),
                com.xingong.activitymanage.system.controller.ClassController.class.getMethod("list", Long.class));

        for (Method target : dictListMethods) {
            String label = target.getDeclaringClass().getSimpleName() + ".list";
            RequiresRole annotation = target.getAnnotation(RequiresRole.class);
            assertNotNull(annotation, label + " 必须标注 @RequiresRole");
            assertEquals(List.of("ADMIN"), List.of(annotation.value()), label + " 必须保持 ADMIN-only");

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> roleCheckAspect.checkRole(annotation));
            assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode(),
                    "负责人不应再直接调用 " + label);
        }
    }

    // ---------- 3. 条件编辑权限 ----------

    @Test
    void 负责人_可配置自己的活动条件并原样回填() {
        long ownerId = createUser();
        long activityId = createDraftActivity(ownerId);

        Long majorId = firstId("SELECT id FROM major ORDER BY id LIMIT 1");
        Long gradeId = firstId("SELECT id FROM grade ORDER BY id LIMIT 1");
        Long classId = firstId("SELECT id FROM student_class ORDER BY id LIMIT 1");
        Long skillId = firstId("SELECT id FROM tag WHERE tag_type=2 ORDER BY id LIMIT 1");

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityConditionDTO dto = new ActivityConditionDTO();
        dto.setMajorIds(List.of(majorId));
        dto.setGradeIds(List.of(gradeId));
        dto.setClassIds(List.of(classId));
        dto.setSkillIds(List.of(skillId));
        activityService.saveConditions(activityId, dto);

        ActivityConditionVO saved = activityService.getConditions(activityId);
        assertEquals(List.of(majorId), saved.getMajorIds(), "专业 ID 必须原样回填");
        assertEquals(List.of(gradeId), saved.getGradeIds());
        assertEquals(List.of(classId), saved.getClassIds());
        assertEquals(List.of(skillId), saved.getSkillIds());
        // 名称同步返回，页面无需再调 ADMIN 字典接口
        assertEquals(1, saved.getMajorNames().size());
        assertEquals(1, saved.getSkillNames().size());
    }

    @Test
    void 负责人_不可配置他人活动条件() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createDraftActivity(otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityConditionDTO dto = new ActivityConditionDTO();
        dto.setMajorIds(List.of(firstId("SELECT id FROM major ORDER BY id LIMIT 1")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.saveConditions(activityId, dto));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 负责人_不可查看他人活动条件() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createDraftActivity(otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.getConditions(activityId));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 学生_不可修改活动条件() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long activityId = createDraftActivity(ownerId);

        setAuth(studentUserId, "STUDENT");
        ActivityConditionDTO dto = new ActivityConditionDTO();
        dto.setMajorIds(List.of(firstId("SELECT id FROM major ORDER BY id LIMIT 1")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.saveConditions(activityId, dto));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    void 学生_不可获取条件配置字典() throws Exception {
        long studentUserId = createUser();
        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> roleCheckAspect.checkRole(annotationOf("saveConditions", Long.class,
                        com.xingong.activitymanage.activity.dto.ActivityConditionDTO.class)));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
    }
}

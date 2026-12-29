package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.dto.AttendanceQuery;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 活动所有权审计（Phase 14-4）。
 *
 * <p>逐个核对负责人接口的归属校验：ADMIN 可管理全部；负责人只能操作自己创建的活动，
 * 操作他人 activityId 必须 403；学生一律 403。校验必须落在 Service 层，而不是只靠 Controller 注解。</p>
 */
@SpringBootTest
class ActivityOwnershipTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityService activityService;
    @Autowired
    private RegistrationService registrationService;
    @Autowired
    private AttendanceService attendanceService;
    @Autowired
    private EvaluationService evaluationService;
    @Autowired
    private ActivityResultService activityResultService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p14own" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P14归属测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createActivity(long creatorId, int status) {
        return createActivity(creatorId, status, LocalDateTime.now().plusDays(5));
    }

    /** start 为过去时间的活动：成果照片上传要求活动已结束（按 end_time 判定） */
    private long createEndedActivity(long creatorId) {
        return createActivity(creatorId, ActivityStatus.ENDED, LocalDateTime.now().minusDays(2));
    }

    private long createActivity(long creatorId, int status, LocalDateTime start) {
        int s = SEQ.incrementAndGet();
        String name = "P14归属活动" + s;
        LocalDateTime end = start.plusHours(2);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,100,?,?)",
                name, start.format(FMT), end.format(FMT),
                start.minusDays(2).format(FMT), start.minusMinutes(1).format(FMT), status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p14own");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void assertForbidden(Runnable action, String label) {
        BusinessException ex = assertThrows(BusinessException.class, action::run, label + " 必须被拒绝");
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode(), label + " 应返回 403");
    }

    private RegistrationQuery registrationQuery(long activityId) {
        RegistrationQuery q = new RegistrationQuery();
        q.setActivityId(activityId);
        return q;
    }

    private AttendanceQuery attendanceQuery(long activityId) {
        AttendanceQuery q = new AttendanceQuery();
        q.setActivityId(activityId);
        return q;
    }

    private EvaluationQuery evaluationQuery(long activityId) {
        EvaluationQuery q = new EvaluationQuery();
        q.setActivityId(activityId);
        return q;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_result WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_audit WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 1. 负责人操作他人活动：全部必须 403 ----------

    @Test
    void 负责人操作他人活动_修改被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.DRAFT);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setActivityName("被篡改的活动");
        assertForbidden(() -> activityService.update(activityId, dto), "修改他人活动");
    }

    @Test
    void 负责人操作他人活动_删除被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.DRAFT);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> activityService.delete(activityId), "删除他人活动");
    }

    @Test
    void 负责人操作他人活动_提交审核被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.DRAFT);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> activityService.submit(activityId), "提交他人活动");
    }

    @Test
    void 负责人操作他人活动_取消被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityCancelDTO dto = new ActivityCancelDTO();
        dto.setCancelReason("越权取消");
        assertForbidden(() -> activityService.cancel(activityId, dto), "取消他人活动");
    }

    @Test
    void 负责人查看他人活动_报名名单被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> registrationService.page(registrationQuery(activityId)), "查看他人活动报名名单");
    }

    @Test
    void 负责人查看他人活动_签到名单被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> attendanceService.page(attendanceQuery(activityId)), "查看他人活动签到名单");
    }

    @Test
    void 负责人查看他人活动_签到统计被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> attendanceService.stats(activityId), "查看他人活动签到统计");
    }

    @Test
    void 负责人查看他人活动_代签到候选人被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> attendanceService.listCandidates(activityId, null), "查看他人活动代签到候选人");
    }

    @Test
    void 负责人操作他人活动_代签到被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> attendanceService.manualSignIn(activityId, 1L, "现场核实到场"), "替他人活动代签到");
    }

    @Test
    void 负责人查看他人活动_评价列表被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> evaluationService.page(evaluationQuery(activityId)), "查看他人活动评价");
    }

    @Test
    void 负责人查看他人活动_成果照片列表被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> activityResultService.list(activityId), "查看他人活动成果照片");
    }

    @Test
    void 负责人操作他人活动_上传成果照片被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(otherOwnerId, ActivityStatus.PUBLISHED);

        setAuth(ownerId, "ACTIVITY_OWNER");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3});
        assertForbidden(() -> activityResultService.upload(activityId, file), "上传他人活动成果照片");
    }

    @Test
    void 负责人操作他人成果_删除被拒() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createEndedActivity(otherOwnerId);

        // 由他人上传一条成果，再由当前负责人尝试删除
        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1});
        Long resultId = activityResultService.upload(activityId, file).getId();

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertForbidden(() -> activityResultService.delete(resultId), "删除他人活动成果照片");
    }

    // ---------- 2. 负责人操作自己的活动：允许 ----------

    @Test
    void 负责人操作自己的活动_全部允许() {
        long ownerId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.DRAFT);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setActivityName("自己的活动改名");
        dto.setTypeId(1L);
        dto.setStartTime(LocalDateTime.now().plusDays(6));
        dto.setEndTime(LocalDateTime.now().plusDays(6).plusHours(2));
        dto.setSignupEndTime(LocalDateTime.now().plusDays(6).minusMinutes(1));
        dto.setMaxParticipants(50);

        assertDoesNotThrow(() -> activityService.update(activityId, dto));
        assertDoesNotThrow(() -> activityService.getConditions(activityId));
        assertDoesNotThrow(() -> registrationService.page(registrationQuery(activityId)));
        assertDoesNotThrow(() -> attendanceService.page(attendanceQuery(activityId)));
        assertDoesNotThrow(() -> attendanceService.stats(activityId));
        assertDoesNotThrow(() -> attendanceService.listCandidates(activityId, null));
        assertDoesNotThrow(() -> evaluationService.page(evaluationQuery(activityId)));
        assertDoesNotThrow(() -> activityResultService.list(activityId));
        assertDoesNotThrow(() -> activityService.submit(activityId));
    }

    // ---------- 3. 学生：管理接口一律 403 ----------

    @Test
    void 学生操作活动管理接口_一律被拒() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED);

        setAuth(studentUserId, "STUDENT");
        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setDescription("学生改简介");

        assertForbidden(() -> activityService.update(activityId, dto), "学生修改活动");
        assertForbidden(() -> activityService.delete(activityId), "学生删除活动");
        assertForbidden(() -> activityService.submit(activityId), "学生提交活动");
        assertForbidden(() -> registrationService.page(registrationQuery(activityId)), "学生查看报名名单");
        assertForbidden(() -> attendanceService.page(attendanceQuery(activityId)), "学生查看签到名单");
        assertForbidden(() -> attendanceService.stats(activityId), "学生查看签到统计");
        assertForbidden(() -> attendanceService.listCandidates(activityId, null), "学生查看代签到候选人");
        assertForbidden(() -> attendanceService.manualSignIn(activityId, 1L, "现场核实到场"), "学生代签到");
        assertForbidden(() -> evaluationService.page(evaluationQuery(activityId)), "学生查看评价列表");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3});
        assertForbidden(() -> activityResultService.upload(activityId, file), "学生上传成果照片");
        assertForbidden(() -> activityService.saveConditions(activityId, new com.xingong.activitymanage
                .activity.dto.ActivityConditionDTO()), "学生修改活动条件");
    }

    @Test
    void 学生_可查看已发布活动的成果照片() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long activityId = createEndedActivity(ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1});
        activityResultService.upload(activityId, file);

        setAuth(studentUserId, "STUDENT");
        assertEquals(1, activityResultService.list(activityId).size(), "学生应能查看活动成果");
    }

    // ---------- 4. 管理员：可管理他人活动 ----------

    @Test
    void 管理员_可管理他人活动() {
        long adminId = createUser();
        long ownerId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.DRAFT);

        setAuth(adminId, "ADMIN");
        assertDoesNotThrow(() -> activityService.getConditions(activityId));
        assertDoesNotThrow(() -> registrationService.page(registrationQuery(activityId)));
        assertDoesNotThrow(() -> attendanceService.page(attendanceQuery(activityId)));
        assertDoesNotThrow(() -> attendanceService.stats(activityId));
        assertDoesNotThrow(() -> evaluationService.page(evaluationQuery(activityId)));
        assertDoesNotThrow(() -> activityResultService.list(activityId));

        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setActivityName("管理员改名");
        dto.setTypeId(1L);
        dto.setStartTime(LocalDateTime.now().plusDays(6));
        dto.setEndTime(LocalDateTime.now().plusDays(6).plusHours(2));
        dto.setSignupEndTime(LocalDateTime.now().plusDays(6).minusMinutes(1));
        dto.setMaxParticipants(80);
        assertDoesNotThrow(() -> activityService.update(activityId, dto));
    }

    // ---------- 5. 列表范围：负责人只能看到自己的活动 ----------

    @Test
    void 负责人活动列表_只返回自己创建的活动() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long mine = createActivity(ownerId, ActivityStatus.DRAFT);
        long others = createActivity(otherOwnerId, ActivityStatus.DRAFT);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityQuery query = new ActivityQuery();
        query.setPageSize(100);
        // 前端即使伪造 creatorId 也会被服务层覆盖为当前用户
        query.setCreatorId(otherOwnerId);

        List<Long> ids = activityService.page(query).getRows().stream()
                .map(vo -> vo.getId()).toList();
        assertEquals(true, ids.contains(mine), "负责人应看到自己创建的活动");
        assertEquals(false, ids.contains(others), "负责人不应看到他人创建的活动（creatorId 被服务层覆盖）");
    }

    @Test
    void 学生活动列表_只能看到已发布及以上的活动() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long draft = createActivity(ownerId, ActivityStatus.DRAFT);
        long pending = createActivity(ownerId, ActivityStatus.PENDING);
        long published = createActivity(ownerId, ActivityStatus.PUBLISHED);

        setAuth(studentUserId, "STUDENT");
        ActivityQuery query = new ActivityQuery();
        query.setPageSize(100);
        // 学生即使传 minStatus=0 也会被覆盖
        query.setMinStatus(ActivityStatus.DRAFT);

        List<Long> ids = activityService.page(query).getRows().stream()
                .map(vo -> vo.getId()).toList();
        assertEquals(false, ids.contains(draft), "学生不应看到草稿");
        assertEquals(false, ids.contains(pending), "学生不应看到待审核活动");
        assertEquals(true, ids.contains(published), "学生应看到已发布活动");
    }
}

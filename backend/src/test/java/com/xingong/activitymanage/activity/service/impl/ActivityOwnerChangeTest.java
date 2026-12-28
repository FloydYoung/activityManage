package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityOwnerChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.service.ActivityOwnerService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeResultVO;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.notice.service.NoticeService;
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

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动负责人指派/转交：候选、权限、历史、权限迁移与事务回滚。
 *
 * <p>活动 creator_id 即当前负责人；夹具全部使用独立用户/活动，结束后清理。</p>
 */
@SpringBootTest
class ActivityOwnerChangeTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private ActivityOwnerService activityOwnerService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private NoticeService noticeService;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    private long createUser(String prefix, int status, boolean ownerRole) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,?)",
                username, "x", prefix + "负责人" + s, status);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        if (ownerRole) {
            Long roleId = jdbcTemplate.queryForObject(
                    "SELECT id FROM builtin_global_role WHERE role_code='ACTIVITY_OWNER'", Long.class);
            jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", userId, roleId);
        }
        return userId;
    }

    private long createActivity(long creatorId, String prefix) {
        int s = SEQ.incrementAndGet();
        String name = prefix + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,'1','负责人测试','测试地点','2026-12-20 09:00:00','2026-12-20 11:00:00',"
                        + "'2026-12-19 18:00:00',50,2,?)",
                name, creatorId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private ActivityOwnerChangeDTO dto(long ownerId, String reason) {
        ActivityOwnerChangeDTO dto = new ActivityOwnerChangeDTO();
        dto.setOwnerId(ownerId);
        dto.setReason(reason);
        return dto;
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("owner-test");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        if (!userIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(userIds.size(), "?"));
            jdbcTemplate.update("DELETE FROM sys_notice WHERE user_id IN (" + placeholders + ")",
                    userIds.toArray());
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", activityId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
        reset(noticeService);
        userIds.clear();
        activityIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 首次指派与后续转交写入历史并可追溯() {
        long ownerA = createUser("ownerA", 1, true);
        long ownerB = createUser("ownerB", 1, true);
        long activityId = createActivity(1L, "负责人历史活动");
        java.util.Map<String, Object> activityBefore = jdbcTemplate.queryForMap(
                "SELECT id, activity_name, type_id, start_time, end_time, max_participants, status FROM activity WHERE id=?",
                activityId);

        setAuth(1L, "ADMIN");
        ActivityOwnerChangeResultVO assignResult =
                activityOwnerService.changeOwner(activityId, dto(ownerA, "首次分配负责人"));
        assertFalse(assignResult.isTransfer());
        assertTrue(assignResult.getNotification().isSuccess());
        assertEquals(1, assignResult.getNotification().getSentCount());

        Long creator = jdbcTemplate.queryForObject(
                "SELECT creator_id FROM activity WHERE id=?", Long.class, activityId);
        assertEquals(ownerA, creator);
        List<ActivityOwnerChangeVO> first = activityOwnerService.history(activityId);
        assertEquals(1, first.size());
        ActivityOwnerChangeVO assign = first.get(0);
        assertEquals("OWNER_ASSIGN", assign.getChangeType());
        assertEquals("首次指派", assign.getChangeTypeName());
        assertEquals(1L, assign.getOldOwnerId());
        assertEquals(ownerA, assign.getNewOwnerId());
        assertEquals("首次分配负责人", assign.getReason());
        assertEquals(1L, assign.getOperatorId());
        assertNotNull(assign.getActivityName());
        assertNotNull(assign.getNewOwnerName());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_OWNER_ASSIGNED' "
                        + "AND biz_type='ACTIVITY' AND biz_id=? AND read_status=0",
                Integer.class, ownerA, activityId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_OWNER_ASSIGNED' "
                        + "AND biz_id=?",
                Integer.class, ownerA, activityId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND biz_id=?",
                Integer.class, 1L, activityId));

        ActivityOwnerChangeResultVO transferResult =
                activityOwnerService.changeOwner(activityId, dto(ownerB, "原负责人转岗"));
        assertTrue(transferResult.isTransfer());
        assertEquals(2, transferResult.getNotification().getSentCount());
        Long creator2 = jdbcTemplate.queryForObject(
                "SELECT creator_id FROM activity WHERE id=?", Long.class, activityId);
        assertEquals(ownerB, creator2);

        List<ActivityOwnerChangeVO> history = activityOwnerService.history(activityId);
        assertEquals(2, history.size());
        ActivityOwnerChangeVO transfer = history.get(0);
        assertEquals("OWNER_TRANSFER", transfer.getChangeType());
        assertEquals("负责人转交", transfer.getChangeTypeName());
        assertEquals(ownerA, transfer.getOldOwnerId());
        assertEquals(ownerB, transfer.getNewOwnerId());
        assertEquals("原负责人转岗", transfer.getReason());
        assertEquals(ownerA, history.get(1).getNewOwnerId());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_OWNER_REMOVED' "
                        + "AND biz_type='ACTIVITY' AND biz_id=? AND read_status=0",
                Integer.class, ownerA, activityId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_OWNER_TRANSFERRED' "
                        + "AND biz_type='ACTIVITY' AND biz_id=? AND read_status=0",
                Integer.class, ownerB, activityId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND biz_id=?",
                Integer.class, 1L, activityId));

        // 负责人变更只更新 creator_id，不改变活动 ID、名称、状态、时间、容量及报名数据
        java.util.Map<String, Object> activityAfter = jdbcTemplate.queryForMap(
                "SELECT id, activity_name, type_id, start_time, end_time, max_participants, status FROM activity WHERE id=?",
                activityId);
        assertEquals(activityBefore, activityAfter);
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=?", Integer.class, activityId));
    }

    @Test
    void 候选负责人只包含启用且具有负责人角色的账号并支持关键字() {
        long enabledOwner = createUser("candidateA", 1, true);
        long disabledOwner = createUser("candidateB", 0, true);
        long normalUser = createUser("candidateC", 1, false);

        setAuth(1L, "ADMIN");
        List<ActivityOwnerCandidateVO> all = activityOwnerService.listCandidates(null);
        List<Long> ids = all.stream().map(ActivityOwnerCandidateVO::getId).toList();
        assertTrue(ids.contains(enabledOwner));
        assertFalse(ids.contains(disabledOwner));
        assertFalse(ids.contains(normalUser));

        String username = jdbcTemplate.queryForObject(
                "SELECT username FROM sys_user WHERE id=?", String.class, enabledOwner);
        List<ActivityOwnerCandidateVO> filtered = activityOwnerService.listCandidates(username);
        assertEquals(1, filtered.size());
        assertEquals(enabledOwner, filtered.get(0).getId());
    }

    @Test
    void 无效负责人停用账号无角色账号重复指派和不存在的活动均被拒绝() {
        long ownerA = createUser("rejectA", 1, true);
        long disabledOwner = createUser("rejectB", 0, true);
        long normalUser = createUser("rejectC", 1, false);
        long activityId = createActivity(1L, "负责人校验活动");
        setAuth(1L, "ADMIN");

        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(99999999L, "不存在")));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(disabledOwner, "停用账号")));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(normalUser, "无负责人角色")));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(ownerA, "  ")));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(99999999L, dto(ownerA, "活动不存在")));

        activityOwnerService.changeOwner(activityId, dto(ownerA, "正常指派"));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(ownerA, "重复指派")));
        // 重复指派被拒绝，不重复写变更记录，也不重复发通知
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Integer.class, activityId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND biz_id=?",
                Integer.class, ownerA, activityId));
    }

    @Test
    void 转交后原负责人失去权限新负责人获得权限() {
        long ownerA = createUser("permA", 1, true);
        long ownerB = createUser("permB", 1, true);
        long activityId = createActivity(1L, "负责人权限活动");
        setAuth(1L, "ADMIN");
        activityOwnerService.changeOwner(activityId, dto(ownerA, "指派给A"));

        setAuth(ownerA, "ACTIVITY_OWNER");
        assertNotNull(activityService.getDetail(activityId));
        PageResult<ActivityVO> pageA = activityService.page(new ActivityQuery());
        assertEquals(1, pageA.getTotal());

        setAuth(1L, "ADMIN");
        activityOwnerService.changeOwner(activityId, dto(ownerB, "转交给B"));

        setAuth(ownerA, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> activityService.getDetail(activityId));
        assertEquals(0, activityService.page(new ActivityQuery()).getTotal());
        assertThrows(BusinessException.class, () -> activityOwnerService.history(activityId));
        assertThrows(BusinessException.class,
                () -> activityOwnerService.changeOwner(activityId, dto(ownerB, "越权操作")));

        setAuth(ownerB, "ACTIVITY_OWNER");
        assertNotNull(activityService.getDetail(activityId));
        assertEquals(1, activityService.page(new ActivityQuery()).getTotal());
        assertNotNull(activityOwnerService.history(activityId));
    }

    @Test
    void 通知发送失败时负责人变更仍成功并返回失败状态() {
        long ownerA = createUser("noticeFailA", 1, true);
        long activityId = createActivity(1L, "负责人通知失败活动");
        setAuth(1L, "ADMIN");
        doReturn(false).when(noticeService).sendNow(anyLong(), anyString(), anyString(),
                anyString(), anyString(), anyLong());

        ActivityOwnerChangeResultVO result = activityOwnerService.changeOwner(activityId, dto(ownerA, "通知失败测试"));

        assertEquals(ownerA, jdbcTemplate.queryForObject(
                "SELECT creator_id FROM activity WHERE id=?", Long.class, activityId));
        assertNotNull(activityOwnerService.history(activityId));
        assertFalse(result.getNotification().isSuccess());
        assertEquals(1, result.getNotification().getFailedCount());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND biz_id=?",
                Integer.class, ownerA, activityId));
    }

    @Test
    void 历史记录写入失败时负责人更新整体回滚() {
        long ownerA = createUser("rollbackA", 1, true);
        long activityId = createActivity(1L, "负责人回滚活动");
        // 使用数据库中不存在的操作人 ID：活动更新成功后，历史写入触发外键失败，整个事务回滚
        setAuth(99999999L, "ADMIN");

        assertThrows(Exception.class,
                () -> activityOwnerService.changeOwner(activityId, dto(ownerA, "事务回滚测试")));

        Long creator = jdbcTemplate.queryForObject(
                "SELECT creator_id FROM activity WHERE id=?", Long.class, activityId);
        assertEquals(1L, creator);
        Integer logCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Integer.class, activityId);
        assertEquals(0, logCount);
    }
}

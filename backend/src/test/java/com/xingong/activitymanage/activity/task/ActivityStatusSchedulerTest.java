package com.xingong.activitymanage.activity.task;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Phase 12 (D4) 活动状态机自动流转测试。
 *
 * <p>本类通过 {@code activity.status.auto-refresh.enabled=true} 显式打开定时任务 Bean
 * （其余测试类在 src/test/resources/application.properties 中统一关闭）。测试直接调用
 * Scheduler 的方法而不是等待 @Scheduled 触发，保证确定性。</p>
 *
 * <p>注意：autoStartInProgress / autoEndExpired 是全表 UPDATE（与生产定时任务行为一致、幂等），
 * 因此本测试同时会对库中其他「已到期但状态未流转」的活动生效——这正是生产环境每分钟都在做的事。</p>
 */
@SpringBootTest(properties = "activity.status.auto-refresh.enabled=true")
class ActivityStatusSchedulerTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityStatusScheduler scheduler;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p12su" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P12定时任务测试");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createActivity(int status, LocalDateTime start, LocalDateTime end, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P12状态活动" + s;
        String startStr = start == null ? null : start.format(FMT);
        String endStr = end == null ? null : end.format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'状态流转','慈溪校区',?,?,NULL,?,100,?,?)",
                name, startStr, endStr, startStr, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private int statusOf(long activityId) {
        Integer status = jdbcTemplate.queryForObject("SELECT status FROM activity WHERE id=?", Integer.class, activityId);
        return status == null ? -1 : status;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        userIds.clear();
    }

    // ---------- 已发布 → 进行中 ----------

    @Test
    void 已发布_已开始未结束_转进行中() {
        long ownerId = createUser();
        long id = createActivity(2, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(1), ownerId);

        scheduler.autoStartInProgress();

        assertEquals(3, statusOf(id), "已发布且处于时间窗口内应转为进行中");
    }

    @Test
    void 已发布_未到开始时间_保持不变() {
        long ownerId = createUser();
        long id = createActivity(2, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2), ownerId);

        scheduler.autoStartInProgress();

        assertEquals(2, statusOf(id), "未到开始时间不应流转");
    }

    // ---------- 已发布/进行中 → 已结束 ----------

    @Test
    void 已发布_已过结束时间_直接转已结束() {
        long ownerId = createUser();
        long id = createActivity(2, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2), ownerId);

        scheduler.autoEndExpired();

        assertEquals(4, statusOf(id), "服务停机期间错过的活动应被补流转为已结束");
    }

    @Test
    void 进行中_已过结束时间_转已结束() {
        long ownerId = createUser();
        long id = createActivity(3, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2), ownerId);

        scheduler.autoEndExpired();

        assertEquals(4, statusOf(id), "进行中的活动过期后应转为已结束");
    }

    @Test
    void 进行中_未到结束时间_保持不变() {
        long ownerId = createUser();
        long id = createActivity(3, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(1), ownerId);

        scheduler.autoEndExpired();

        assertEquals(3, statusOf(id), "未到结束时间不应流转");
    }

    // ---------- 边界：不得触碰的状态 ----------

    @Test
    void 草稿_待审核_已取消_不流转() {
        long ownerId = createUser();
        LocalDateTime start = LocalDateTime.now().minusDays(3);
        LocalDateTime end = LocalDateTime.now().minusDays(2);
        long draftId = createActivity(0, start, end, ownerId);
        long pendingId = createActivity(1, start, end, ownerId);
        long cancelledId = createActivity(5, start, end, ownerId);

        scheduler.refreshActivityStatus();

        assertEquals(0, statusOf(draftId), "草稿不应流转");
        assertEquals(1, statusOf(pendingId), "待审核不应流转");
        assertEquals(5, statusOf(cancelledId), "已取消不应流转");
    }

    // 注：schema 中 start_time / end_time 均为 NOT NULL，无法构造「时间为空」的活动，
    // Mapper SQL 中的 IS NOT NULL 条件仅作防御性保留。

    // ---------- 整体刷新与幂等 ----------

    @Test
    void refresh_一次刷新同时处理两类流转() {
        long ownerId = createUser();
        long toStartId = createActivity(2, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(1), ownerId);
        long toEndId = createActivity(3, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2), ownerId);

        scheduler.refreshActivityStatus();

        assertEquals(3, statusOf(toStartId), "应转为进行中");
        assertEquals(4, statusOf(toEndId), "应转为已结束");
    }

    @Test
    void refresh_重复执行无副作用() {
        long ownerId = createUser();
        long inProgressId = createActivity(2, LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(1), ownerId);
        long endedId = createActivity(3, LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2), ownerId);

        scheduler.refreshActivityStatus();
        assertEquals(3, statusOf(inProgressId));
        assertEquals(4, statusOf(endedId));

        int secondStarted = scheduler.autoStartInProgress();
        int secondEnded = scheduler.autoEndExpired();

        assertEquals(0, secondStarted, "第二轮不应再有活动转为进行中");
        assertEquals(0, secondEnded, "第二轮不应再有活动转为已结束");
        assertEquals(3, statusOf(inProgressId), "重复执行不应改变状态");
        assertEquals(4, statusOf(endedId), "重复执行不应改变状态");
    }
}

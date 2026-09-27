package com.xingong.activitymanage.activity.task;

import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 活动状态机自动流转定时任务。
 *
 * <p>需求（3.1 参与者定义）包含「定时任务」：根据活动开始/结束时间自动更新活动状态，
 * 使「已发布 → 进行中 → 已结束」无需人工干预，供前端状态标签与统计/推荐使用。</p>
 *
 * <p>仅流转 PUBLISHED/IN_PROGRESS，不触碰草稿/待审核/已取消；幂等，重复执行无副作用。</p>
 *
 * <p>测试环境通过 {@code activity.status.auto-refresh.enabled=false} 关闭，避免用例中
 * 「已过期的 PUBLISHED 活动」被异步改写导致断言不稳定；关闭后仍可显式调用本方法验证逻辑。</p>
 */
@Component
@ConditionalOnProperty(name = "activity.status.auto-refresh.enabled", havingValue = "true", matchIfMissing = true)
public class ActivityStatusScheduler {

    private static final Logger log = LoggerFactory.getLogger(ActivityStatusScheduler.class);

    private final ActivityMapper activityMapper;

    public ActivityStatusScheduler(ActivityMapper activityMapper) {
        this.activityMapper = activityMapper;
    }

    /** 每分钟刷新一次活动状态 */
    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void refreshActivityStatus() {
        int started = autoStartInProgress();
        int ended = autoEndExpired();
        if (started > 0 || ended > 0) {
            log.info("活动状态自动流转完成：{} 条转为进行中，{} 条转为已结束", started, ended);
        }
    }

    /** 已发布 → 进行中 */
    public int autoStartInProgress() {
        return activityMapper.autoStartInProgress(LocalDateTime.now());
    }

    /** 已发布/进行中 → 已结束 */
    public int autoEndExpired() {
        return activityMapper.autoEndExpired(LocalDateTime.now());
    }
}

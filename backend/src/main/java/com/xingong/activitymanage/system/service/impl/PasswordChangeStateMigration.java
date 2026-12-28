package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 一次性兼容迁移：把旧版本 Redis 中的首次改密标记迁移到 sys_user.must_change_password。
 *
 * <p>迁移后数据库是唯一可靠来源；Redis 旧 key 会被删除。Redis 不可用时只记录警告，
 * 不会把数据库标记改回 0，也不会放行改密限制。</p>
 */
@Component
public class PasswordChangeStateMigration {

    private static final Logger log = LoggerFactory.getLogger(PasswordChangeStateMigration.class);

    private final RedisCache redisCache;
    private final SysUserMapper sysUserMapper;

    public PasswordChangeStateMigration(RedisCache redisCache, SysUserMapper sysUserMapper) {
        this.redisCache = redisCache;
        this.sysUserMapper = sysUserMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void migrateOnStartup() {
        migrateLegacyRedisFlags();
    }

    /**
     * 周期重试：启动时 Redis/数据库短暂不可用不会造成旧标记永久滞留。
     * 只有数据库写入成功后才删除 Redis key；失败 key 保留，下一轮继续补偿。
     */
    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public synchronized void migrateLegacyRedisFlags() {
        Set<String> keys;
        try {
            keys = redisCache.keys(Constants.PASSWORD_CHANGE_REQUIRED_KEY + "*");
        } catch (Exception e) {
            log.warn("旧 Redis 首次改密标记迁移暂时跳过（Redis 不可用）：{}", e.getMessage());
            return;
        }
        if (keys == null || keys.isEmpty()) {
            return;
        }
        int migrated = 0;
        for (String key : keys) {
            String userIdText = key.substring(Constants.PASSWORD_CHANGE_REQUIRED_KEY.length());
            try {
                Long userId = Long.valueOf(userIdText);
                if (sysUserMapper.selectById(userId) != null) {
                    sysUserMapper.updateMustChangePassword(userId, 1);
                    migrated++;
                }
                // 数据库写入成功（或用户已不存在）后才删除旧 key
                redisCache.deleteObject(key);
            } catch (NumberFormatException e) {
                redisCache.deleteObject(key);
            } catch (Exception e) {
                // 保留 key，等待下一次调度补偿；不改变数据库/不默认放行
                log.warn("旧 Redis 首次改密标记迁移失败，保留待重试：key={}", key);
            }
        }
        if (migrated > 0) {
            log.info("已将 {} 个旧 Redis 首次改密标记迁移到数据库", migrated);
        }
    }
}

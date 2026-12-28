package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordChangeStateMigrationTest {

    @Test
    void 数据库写入失败时保留Redis标记并在下一轮补偿() {
        RedisCache redis = mock(RedisCache.class);
        SysUserMapper mapper = mock(SysUserMapper.class);
        String key = Constants.PASSWORD_CHANGE_REQUIRED_KEY + "88";
        when(redis.keys(Constants.PASSWORD_CHANGE_REQUIRED_KEY + "*")).thenReturn(Set.of(key));
        when(mapper.selectById(88L)).thenReturn(new SysUser());
        when(mapper.updateMustChangePassword(eq(88L), eq(1)))
                .thenThrow(new RuntimeException("db busy"))
                .thenReturn(1);

        PasswordChangeStateMigration migration = new PasswordChangeStateMigration(redis, mapper);

        migration.migrateLegacyRedisFlags();
        verify(redis, never()).deleteObject(key);

        migration.migrateLegacyRedisFlags();
        verify(mapper, times(2)).updateMustChangePassword(88L, 1);
        verify(redis, times(1)).deleteObject(key);
    }

    @Test
    void Redis不可用时不影响后续重试() {
        RedisCache redis = mock(RedisCache.class);
        SysUserMapper mapper = mock(SysUserMapper.class);
        when(redis.keys(Constants.PASSWORD_CHANGE_REQUIRED_KEY + "*"))
                .thenThrow(new RuntimeException("redis down"))
                .thenReturn(Set.of());

        PasswordChangeStateMigration migration = new PasswordChangeStateMigration(redis, mapper);

        migration.migrateLegacyRedisFlags();
        migration.migrateLegacyRedisFlags();
        verify(mapper, never()).updateMustChangePassword(anyLong(), eq(1));
    }
}

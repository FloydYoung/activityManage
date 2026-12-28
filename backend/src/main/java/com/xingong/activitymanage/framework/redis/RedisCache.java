package com.xingong.activitymanage.framework.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 缓存操作（StringRedisTemplate + JSON 序列化）
 */
@Component
public class RedisCache {

    // 原子保留剩余 TTL，避免切换工作组织时延长会话或复活已注销的 Token。
    private static final DefaultRedisScript<Long> UPDATE_SESSION = new DefaultRedisScript<>(
            "local ttl = redis.call('PTTL', KEYS[1]); " +
            "if ttl <= 0 then return 0 end; " +
            "if redis.call('SET', KEYS[1], ARGV[1], 'PX', ttl, 'XX') then return 1 end; return 0", Long.class);

    public boolean updateExistingSession(String key, Object value) {
        try {
            return Long.valueOf(1L).equals(redisTemplate.execute(UPDATE_SESSION,
                    List.of(key), objectMapper.writeValueAsString(value)));
        } catch (Exception ex) {
            throw new BusinessException("登录状态更新失败，请重试");
        }
    }

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 写入对象并设置过期时间
     */
    public <T> void setObject(String key, T value, long timeout, TimeUnit unit) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), timeout, unit);
        } catch (Exception e) {
            throw new BusinessException("Redis 缓存写入失败");
        }
    }

    /**
     * 写入对象且不设置过期时间（用于必须持久到用户完成修改的标记）。
     */
    public <T> void setObjectForever(String key, T value) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value));
        } catch (Exception e) {
            throw new BusinessException("Redis 缓存写入失败");
        }
    }

    /**
     * 读取对象，不存在或反序列化失败返回 null
     */
    public <T> T getObject(String key, Class<T> clazz) {
        String json = redisTemplate.opsForValue().get(key);
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 删除 key
     */
    public void deleteObject(String key) {
        redisTemplate.delete(key);
    }

    /** 按模式查询 key（仅用于一次性兼容迁移） */
    public Set<String> keys(String pattern) {
        return redisTemplate.keys(pattern);
    }

    /**
     * 按模式删除所有匹配的 key（用于批量失效某用户全部登录态）
     */
    public void deleteByPattern(String pattern) {
        Set<String> keys = redisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}

package com.xingong.activitymanage.framework.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 缓存操作（StringRedisTemplate + JSON 序列化）
 */
@Component
public class RedisCache {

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

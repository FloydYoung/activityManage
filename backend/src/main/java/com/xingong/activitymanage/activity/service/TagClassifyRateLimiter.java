package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 学生自定义标签 AI 分类频率限制。
 *
 * <p>按登录用户计数，Lua 原子递增并在首次写入时设置窗口过期。
 * 与登录限流不同，这里采取 fail-open：Redis 异常时放行 AI 分类请求，
 * 避免限流组件故障阻断学生正常维护标签；AI 自身失败同样有本地兜底。</p>
 */
@Component
public class TagClassifyRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(TagClassifyRateLimiter.class);
    private static final String KEY_PREFIX = "ai:tag-classify:user:";

    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final int maxRequests;
    private final long windowSeconds;

    public TagClassifyRateLimiter(
            StringRedisTemplate redisTemplate,
            @Value("${ai.tag-classify.max-requests:10}") int maxRequests,
            @Value("${ai.tag-classify.window-seconds:60}") long windowSeconds) {
        this.redisTemplate = redisTemplate;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;
    }

    public void check(Long userId) {
        if (userId == null) {
            throw new BusinessException("登录状态已失效，请重新登录");
        }
        if (maxRequests <= 0) {
            return;
        }
        try {
            Long count = redisTemplate.execute(SCRIPT, List.of(KEY_PREFIX + userId),
                    String.valueOf(windowSeconds));
            if (count != null && count > maxRequests) {
                throw new BusinessException("AI 分类请求过于频繁，请稍后再试");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("标签分类限流 Redis 检查失败，fail-open 放行: {}", e.getMessage());
        }
    }
}

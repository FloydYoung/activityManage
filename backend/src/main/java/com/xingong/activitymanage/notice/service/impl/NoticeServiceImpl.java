package com.xingong.activitymanage.notice.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.notice.dto.NoticeQuery;
import com.xingong.activitymanage.notice.entity.Notice;
import com.xingong.activitymanage.notice.mapper.NoticeMapper;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.notice.vo.NoticeVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 站内通知服务实现
 */
@Service
public class NoticeServiceImpl implements NoticeService {

    private static final Logger log = LoggerFactory.getLogger(NoticeServiceImpl.class);

    /**
     * sys_notice.content 为 utf8mb4 VARCHAR(1000)，MySQL 按字符（Unicode code point）计数。
     * 这里保留 10 个字符余量，并为截断标记预留 1 个字符，最终正文最多 990 个 code point。
     * 不能使用 String.length()：emoji 等增补平面字符在 Java 中占 2 个 UTF-16 code unit。
     */
    private static final int CONTENT_MAX_CODE_POINTS = 990;
    private static final String CONTENT_TRUNCATED_SUFFIX = "…";

    private final NoticeMapper noticeMapper;

    private org.springframework.transaction.support.TransactionTemplate delivery;

    @org.springframework.beans.factory.annotation.Autowired
    void configureDelivery(org.springframework.transaction.PlatformTransactionManager manager) {
        delivery = new org.springframework.transaction.support.TransactionTemplate(manager);
        delivery.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public NoticeServiceImpl(NoticeMapper noticeMapper) {
        this.noticeMapper = noticeMapper;
    }

    @Override
    public PageResult<NoticeVO> page(NoticeQuery query) {
        Long userId = currentUserId();
        String noticeType = query.getNoticeType() == null ? null : query.getNoticeType().trim();
        if (noticeType != null && noticeType.isEmpty()) {
            noticeType = null;
        }
        List<NoticeVO> rows = noticeMapper.selectNoticeList(userId, query.getReadStatus(), noticeType,
                query.getOffset(), query.getPageSize());
        long total = noticeMapper.countNotice(userId, query.getReadStatus(), noticeType);
        return PageResult.of(rows, total);
    }

    @Override
    public long unreadCount() {
        return noticeMapper.countUnread(currentUserId());
    }

    @Override
    public void markRead(Long id) {
        Long userId = currentUserId();
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "通知不存在");
        }
        if (!Objects.equals(notice.getUserId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权操作该通知");
        }
        noticeMapper.markRead(id, userId);
    }

    @Override
    public void markAllRead() {
        noticeMapper.markAllRead(currentUserId());
    }

    @Override
    public void sendAfterCommit(List<Long> userIds, String noticeType, String title, String content,
                                String bizType, Long bizId) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long userId : userIds) {
            if (userId != null) {
                distinct.add(userId);
            }
        }
        runAfterCommit(() -> {
            for (Long userId : distinct) {
                insertQuietly(userId, noticeType, title, content, bizType, bizId);
            }
        });
    }

    @Override
    public void sendAfterCommit(Long userId, String noticeType, String title, String content,
                                String bizType, Long bizId) {
        if (userId == null) {
            return;
        }
        runAfterCommit(() -> insertQuietly(userId, noticeType, title, content, bizType, bizId));
    }

    @Override
    public boolean sendNow(Long userId, String noticeType, String title, String content,
                           String bizType, Long bizId) {
        if (userId == null) {
            return false;
        }
        try {
            return insertNotice(userId, noticeType, title, content, bizType, bizId) > 0;
        } catch (RuntimeException e) {
            log.warn("通知同步写入失败 userId={}, type={}: {}", userId, noticeType, e.getMessage());
            return false;
        }
    }

    // ---------- 内部工具 ----------

    private Long currentUserId() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        return userId;
    }

    /**
     * 事务内注册 afterCommit，事务外直接执行。
     * 通知失败只记录日志，绝不回滚/破坏主业务数据。
     */
    private void runAfterCommit(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    // afterCommit 仍可能绑定已提交的连接，通知使用独立事务。
                    safeRun(() -> delivery.executeWithoutResult(status -> task.run()));
                }
            });
        } else {
            safeRun(task);
        }
    }

    private void safeRun(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.warn("通知发送失败（不影响主业务数据）: {}", e.getMessage());
        }
    }

    private void insertQuietly(Long userId, String noticeType, String title, String content,
                               String bizType, Long bizId) {
        try {
            insertNotice(userId, noticeType, title, content, bizType, bizId);
        } catch (RuntimeException e) {
            log.warn("通知写入失败 userId={}, type={}: {}", userId, noticeType, e.getMessage());
        }
    }

    private int insertNotice(Long userId, String noticeType, String title, String content,
                             String bizType, Long bizId) {
        Notice notice = new Notice();
        notice.setUserId(userId);
        notice.setNoticeType(noticeType);
        notice.setTitle(title);
        notice.setContent(limitContent(userId, noticeType, content));
        notice.setBizType(bizType);
        notice.setBizId(bizId);
        return noticeMapper.insert(notice);
    }

    /**
     * 所有通知最终都经过此入口入库，因此在这里统一保证正文不超过数据库字段容量。
     * 仅按 code point 截断，避免切断代理对；正常内容、空串和 null 保持原样。
     */
    private String limitContent(Long userId, String noticeType, String content) {
        if (content == null) {
            return null;
        }
        int codePoints = content.codePointCount(0, content.length());
        if (codePoints <= CONTENT_MAX_CODE_POINTS) {
            return content;
        }
        int endIndex = content.offsetByCodePoints(0, CONTENT_MAX_CODE_POINTS - 1);
        String limited = content.substring(0, endIndex) + CONTENT_TRUNCATED_SUFFIX;
        log.warn("通知正文超长已截断 userId={}, type={}, originalCodePoints={}, maxCodePoints={}",
                userId, noticeType, codePoints, CONTENT_MAX_CODE_POINTS);
        return limited;
    }
}

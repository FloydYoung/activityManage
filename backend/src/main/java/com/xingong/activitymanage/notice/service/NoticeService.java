package com.xingong.activitymanage.notice.service;

import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.notice.dto.NoticeQuery;
import com.xingong.activitymanage.notice.vo.NoticeVO;

import java.util.List;

/**
 * 站内通知服务
 */
public interface NoticeService {

    /** 当前用户的通知分页 */
    PageResult<NoticeVO> page(NoticeQuery query);

    /** 当前用户未读通知数 */
    long unreadCount();

    /** 标记当前用户的一条通知为已读 */
    void markRead(Long id);

    /** 标记当前用户全部通知为已读 */
    void markAllRead();

    /**
     * 在当前事务提交后向指定用户发送通知。
     *
     * <p>通知写入失败只记录日志，不影响已经成功的活动业务操作。</p>
     */
    void sendAfterCommit(List<Long> userIds, String noticeType, String title, String content,
                         String bizType, Long bizId);

    /** 向单个用户发送通知（内容因人而异时使用），同样在事务提交后执行 */
    void sendAfterCommit(Long userId, String noticeType, String title, String content,
                         String bizType, Long bizId);

    /**
     * 在当前事务内同步写入一条通知，并返回是否写入成功。
     *
     * <p>失败只记录日志并返回 false，不抛出异常；供需要即时反馈通知结果的业务使用。
     * 该类业务成功后仍应保证负责人变更等主数据不受通知失败影响。</p>
     */
    boolean sendNow(Long userId, String noticeType, String title, String content,
                    String bizType, Long bizId);
}

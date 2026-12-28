package com.xingong.activitymanage.notice.mapper;

import com.xingong.activitymanage.notice.entity.Notice;
import com.xingong.activitymanage.notice.vo.NoticeVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 站内通知 Mapper
 */
@Mapper
public interface NoticeMapper {

    int insert(Notice notice);

    /** 公告群发：同一事务内批量写入接收人通知明细 */
    int insertAnnouncementBatch(@Param("announcementId") Long announcementId,
                                @Param("userIds") List<Long> userIds,
                                @Param("title") String title,
                                @Param("content") String content);

    List<NoticeVO> selectNoticeList(@Param("userId") Long userId,
                                    @Param("readStatus") Integer readStatus,
                                    @Param("noticeType") String noticeType,
                                    @Param("offset") int offset,
                                    @Param("pageSize") int pageSize);

    long countNotice(@Param("userId") Long userId,
                     @Param("readStatus") Integer readStatus,
                     @Param("noticeType") String noticeType);

    Notice selectById(Long id);

    /** 标记已读（必须同时匹配接收人，避免越权修改他人通知） */
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    int markAllRead(@Param("userId") Long userId);

    long countUnread(@Param("userId") Long userId);
}

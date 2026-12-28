package com.xingong.activitymanage.notice.mapper;

import com.xingong.activitymanage.notice.dto.AnnouncementQuery;
import com.xingong.activitymanage.notice.entity.Announcement;
import com.xingong.activitymanage.notice.vo.AnnouncementRecipientVO;
import com.xingong.activitymanage.notice.vo.AnnouncementVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理员公告 Mapper。
 */
@Mapper
public interface AnnouncementMapper {

    int insert(Announcement announcement);

    int updateDraft(Announcement announcement);

    int deleteDraft(@Param("id") Long id);

    Announcement selectById(@Param("id") Long id);

    Announcement selectByIdForUpdate(@Param("id") Long id);

    List<AnnouncementVO> selectPage(AnnouncementQuery query);

    long countPage(AnnouncementQuery query);

    AnnouncementVO selectDetail(@Param("id") Long id);

    int updateSent(@Param("id") Long id,
                   @Param("recipientCount") int recipientCount,
                   @Param("sentAt") LocalDateTime sentAt);

    /** 校验目标ID是否存在（scope=MAJOR/GRADE/CLASS/STUDENT） */
    List<Long> selectExistingTargetIds(@Param("scope") String scope,
                                       @Param("ids") List<Long> ids);

    /** 目标展示名称（用于 target_desc） */
    List<String> selectTargetNames(@Param("scope") String scope,
                                   @Param("ids") List<Long> ids);

    /** 实际接收人用户ID（去重、启用、STUDENT角色、有效学生档案） */
    List<Long> selectRecipientUserIds(@Param("scope") String scope,
                                      @Param("ids") List<Long> ids);

    /** 预览接收学生样例，最多 limit 条 */
    List<AnnouncementRecipientVO> selectRecipientSamples(@Param("scope") String scope,
                                                         @Param("ids") List<Long> ids,
                                                         @Param("limit") int limit);
}

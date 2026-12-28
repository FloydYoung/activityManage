package com.xingong.activitymanage.notice.service;

import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.notice.dto.AnnouncementPreviewDTO;
import com.xingong.activitymanage.notice.dto.AnnouncementQuery;
import com.xingong.activitymanage.notice.dto.AnnouncementSaveDTO;
import com.xingong.activitymanage.notice.vo.AnnouncementPreviewVO;
import com.xingong.activitymanage.notice.vo.AnnouncementVO;

/**
 * 管理员公告服务。
 */
public interface AnnouncementService {

    PageResult<AnnouncementVO> page(AnnouncementQuery query);

    AnnouncementVO detail(Long id);

    Long create(AnnouncementSaveDTO dto);

    void update(Long id, AnnouncementSaveDTO dto);

    void delete(Long id);

    AnnouncementPreviewVO preview(AnnouncementPreviewDTO dto);

    void send(Long id);
}

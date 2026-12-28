package com.xingong.activitymanage.notice.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 站内通知分页查询条件
 */
public class NoticeQuery extends PageQuery {

    /** 已读状态：null=全部，0=未读，1=已读 */
    private Integer readStatus;

    /** 通知类型：null=全部，ANNOUNCEMENT=公告，其他类型按实际 notice_type 精确匹配 */
    private String noticeType;

    public Integer getReadStatus() {
        return readStatus;
    }

    public void setReadStatus(Integer readStatus) {
        this.readStatus = readStatus;
    }

    public String getNoticeType() {
        return noticeType;
    }

    public void setNoticeType(String noticeType) {
        this.noticeType = noticeType;
    }
}

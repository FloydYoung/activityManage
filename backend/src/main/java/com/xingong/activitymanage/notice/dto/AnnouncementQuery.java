package com.xingong.activitymanage.notice.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 公告分页查询。
 */
public class AnnouncementQuery extends PageQuery {

    /** 标题模糊搜索 */
    private String keyword;

    /** 状态：0=草稿，1=已发送；null=全部 */
    private Integer status;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}

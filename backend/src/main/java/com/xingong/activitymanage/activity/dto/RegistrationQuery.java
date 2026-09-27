package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 报名名单分页查询条件
 */
public class RegistrationQuery extends PageQuery {

    /** 活动ID（由路径参数传入） */
    private Long activityId;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }
}

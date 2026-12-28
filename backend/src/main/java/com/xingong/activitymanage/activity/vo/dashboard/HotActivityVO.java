package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 热门活动排行项。
 *
 * <p>只统计已发布及之后（已发布/进行中/已结束/已归档）且未取消的活动；
 * registrationCount 为报名状态=1 的记录数，checkedInCount 为签到记录数。
 * 两个数字口径不同，不得互相替代。</p>
 */
public class HotActivityVO {

    private Long activityId;
    private String activityName;
    private String typeName;
    private Integer status;
    private Long registrationCount;
    private Long checkedInCount;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getRegistrationCount() {
        return registrationCount;
    }

    public void setRegistrationCount(Long registrationCount) {
        this.registrationCount = registrationCount;
    }

    public Long getCheckedInCount() {
        return checkedInCount;
    }

    public void setCheckedInCount(Long checkedInCount) {
        this.checkedInCount = checkedInCount;
    }
}

package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 活动类型维度的活动数、当前有效报名数、已签到数。
 */
public class TypeMetricVO {

    private String name;
    private Long activityCount;
    private Long registrationCount;
    private Long checkedInCount;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getActivityCount() {
        return activityCount;
    }

    public void setActivityCount(Long activityCount) {
        this.activityCount = activityCount;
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

package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 月度趋势项：新增活动数 + 新增报名记录数 + 实际签到记录数。
 *
 * <p>三个指标分别使用 activity.create_time、registration.create_time、attendance.check_time，
 * 不得互相替代。</p>
 */
public class TrendItemVO {

    /** yyyy-MM */
    private String month;
    private Long activityCount;
    private Long registrationCount;
    private Long checkedInCount;

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        this.month = month;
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

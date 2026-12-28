package com.xingong.activitymanage.student.dto;

/**
 * 成长画像参与聚合（个人或年级内单个学生）。
 *
 * <p>活动数、类型数、参与月份数均来自真实签到记录；一条报名最多一条签到，
 * 报名对（活动, 学生）唯一，因此活动数不会重复。</p>
 */
public class GrowthAggregateDTO {

    private Long studentId;
    private long activityCount;
    private long typeCount;
    private long monthCount;

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public long getActivityCount() {
        return activityCount;
    }

    public void setActivityCount(long activityCount) {
        this.activityCount = activityCount;
    }

    public long getTypeCount() {
        return typeCount;
    }

    public void setTypeCount(long typeCount) {
        this.typeCount = typeCount;
    }

    public long getMonthCount() {
        return monthCount;
    }

    public void setMonthCount(long monthCount) {
        this.monthCount = monthCount;
    }
}

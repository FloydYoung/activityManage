package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 兴趣标签参与分析项。
 *
 * <p>统计口径：
 * <ul>
 *   <li>studentCount = 持有该兴趣标签的学生人数（去重）</li>
 *   <li>participatingStudentCount = 其中至少有一条当前有效报名（status=1）的学生人数（去重）</li>
 *   <li>registrationCount = 这些学生当前有效报名记录数（人次，可重复计入）</li>
 * </ul>
 * 当前有效报名 = registration.status = 1 且所属活动未被取消（activity.status != 5）。
 * ACTIVITY_OWNER 范围下只统计在其本人活动中有报名记录的学生。</p>
 */
public class InterestTagVO {

    private String name;
    private Long studentCount;
    private Long participatingStudentCount;
    private Long registrationCount;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getStudentCount() {
        return studentCount;
    }

    public void setStudentCount(Long studentCount) {
        this.studentCount = studentCount;
    }

    public Long getParticipatingStudentCount() {
        return participatingStudentCount;
    }

    public void setParticipatingStudentCount(Long participatingStudentCount) {
        this.participatingStudentCount = participatingStudentCount;
    }

    public Long getRegistrationCount() {
        return registrationCount;
    }

    public void setRegistrationCount(Long registrationCount) {
        this.registrationCount = registrationCount;
    }
}

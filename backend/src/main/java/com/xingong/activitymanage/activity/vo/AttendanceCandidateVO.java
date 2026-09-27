package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 代签到候选学生响应对象（有效报名记录 + 签到状态，供负责人按学号/姓名搜索后签到）
 */
public class AttendanceCandidateVO {

    private Long registrationId;
    private String studentName;
    private String studentNo;
    private String className;
    /** 签到时间（null=未签到） */
    private LocalDateTime checkTime;

    public Long getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(Long registrationId) {
        this.registrationId = registrationId;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public LocalDateTime getCheckTime() {
        return checkTime;
    }

    public void setCheckTime(LocalDateTime checkTime) {
        this.checkTime = checkTime;
    }

    /** 是否已签到（checkTime 为空表示未签到） */
    public Boolean getSigned() {
        return checkTime != null;
    }
}

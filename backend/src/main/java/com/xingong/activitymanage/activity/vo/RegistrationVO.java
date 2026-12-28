package com.xingong.activitymanage.activity.vo;

import com.xingong.activitymanage.activity.constant.RegistrationStatus;

import java.time.LocalDateTime;

/**
 * 报名名单响应对象（含学生姓名、学号、专业/年级/班级信息）
 */
public class RegistrationVO {
    public String sourceType;

    private Long id;
    private Long activityId;
    /** 活动名称（仅导出查询填充，分页接口不返回） */
    private String activityName;
    private Long studentId;
    private String studentName;
    private String studentNo;
    private String username;
    private String majorName;
    private String gradeName;
    private String className;
    private Integer status;
    private LocalDateTime registerTime;
    private LocalDateTime cancelTime;
    private String cancelReason;
    private LocalDateTime confirmTime;
    /** 签到时间（null=未签到；来自 attendance 表，与报名状态无关） */
    private LocalDateTime checkTime;
    public LocalDateTime checkoutTime;
    public String attendanceMode,checkMethod,checkoutMethod;
    public Integer activityStatus;
    public boolean isEffective() {
        return Integer.valueOf(1).equals(getStatus()) && !Integer.valueOf(5).equals(activityStatus)
            && checkTime!=null && (!"CHECK_IN_OUT".equals(attendanceMode) || checkoutTime!=null);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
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

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }

    public String getGradeName() {
        return gradeName;
    }

    public void setGradeName(String gradeName) {
        this.gradeName = gradeName;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public LocalDateTime getRegisterTime() {
        return registerTime;
    }

    public void setRegisterTime(LocalDateTime registerTime) {
        this.registerTime = registerTime;
    }

    public LocalDateTime getCancelTime() {
        return cancelTime;
    }

    public void setCancelTime(LocalDateTime cancelTime) {
        this.cancelTime = cancelTime;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public LocalDateTime getConfirmTime() {
        return confirmTime;
    }

    public void setConfirmTime(LocalDateTime confirmTime) {
        this.confirmTime = confirmTime;
    }

    public LocalDateTime getCheckTime() {
        return checkTime;
    }

    public void setCheckTime(LocalDateTime checkTime) {
        this.checkTime = checkTime;
    }

    /** 签到状态：只根据 attendance 记录判断，不从报名状态推断 */
    public Boolean getAttendanceStatus() {
        return checkTime != null;
    }

    /** 状态中文名（计算属性，仅用于输出） */
    public String getStatusName() {
        return RegistrationStatus.statusName(status);
    }
}

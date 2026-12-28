package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 学生历史活动记录分页查询条件
 */
public class StudentActivityQuery extends PageQuery {

    /** 活动名称模糊匹配 */
    private String keyword;

    /** 活动类型 */
    private Long activityTypeId;

    /** 报名状态过滤（1=已报名，0=已取消，2=待确认） */
    private Integer status;

    /** 活动状态过滤（0~6，见 ActivityStatus）；为空不过滤 */
    private Integer activityStatus;

    /**
     * status=1 时是否同时包含「延期后待确认」（status=2）的记录。
     * 用于「我的报名」：待确认仍属于学生当前需要处理的报名，必须可见。
     */
    private Boolean includePending;

    /**
     * 仅查询「已成功报名且尚未开始」的活动（首页「我报名的即将开始的活动」使用）。
     * 为 true 时后端固定要求 registration.status=1，并且活动状态为已发布/进行中、
     * 开始时间晚于当前时间，按开始时间升序返回。
     */
    private Boolean upcoming;

    /** 内部使用：学生ID（由服务层从 JWT 解析后注入，禁止前端传入） */
    private Long studentId;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Long getActivityTypeId() {
        return activityTypeId;
    }

    public void setActivityTypeId(Long activityTypeId) {
        this.activityTypeId = activityTypeId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getActivityStatus() {
        return activityStatus;
    }

    public void setActivityStatus(Integer activityStatus) {
        this.activityStatus = activityStatus;
    }

    public Boolean getIncludePending() {
        return includePending;
    }

    public void setIncludePending(Boolean includePending) {
        this.includePending = includePending;
    }

    public Boolean getUpcoming() {
        return upcoming;
    }

    public void setUpcoming(Boolean upcoming) {
        this.upcoming = upcoming;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }
}

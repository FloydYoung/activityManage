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

    /** 报名状态过滤（1=已报名，0=已取消） */
    private Integer status;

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

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }
}

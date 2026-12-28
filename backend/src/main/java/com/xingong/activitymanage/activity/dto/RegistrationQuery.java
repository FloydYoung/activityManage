package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 报名名单分页查询条件
 */
public class RegistrationQuery extends PageQuery {
    private String sourceType;
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType=sourceType; }


    /** 活动ID（由路径参数传入） */
    private Long activityId;

    /** 姓名或学号模糊搜索 */
    private String keyword;

    /** 报名状态：0=已取消，1=已报名，2=待确认 */
    private Integer status;

    /** 签到状态：0=未签到，1=已签到；与报名状态相互独立 */
    private Integer attendanceStatus;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getAttendanceStatus() {
        return attendanceStatus;
    }

    public void setAttendanceStatus(Integer attendanceStatus) {
        this.attendanceStatus = attendanceStatus;
    }
}

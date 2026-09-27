package com.xingong.activitymanage.student.vo;

/**
 * 活动报名条件引用项（activity_id → 条件ID），供推荐批量取条件集合、避免逐条查询。
 */
public class ActivityConditionRefVO {

    private Long activityId;
    private Long refId;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public Long getRefId() {
        return refId;
    }

    public void setRefId(Long refId) {
        this.refId = refId;
    }
}

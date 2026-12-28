package com.xingong.activitymanage.activity.vo;

import java.util.List;

/**
 * 活动详情响应对象（活动基本信息 + 报名条件 + 审核记录）
 */
public class ActivityDetailVO extends ActivityVO {

    public String executionStage;
    private ActivityConditionVO conditions;
    /** 活动兴趣标签（独立于报名技能条件与学生个人标签） */
    private List<TagVO> interestTags;
    private List<ActivityAuditVO> audits;
    /** 变更历史（管理员/负责人可见；学生详情不返回） */
    private List<ActivityChangeVO> changeLogs;

    public ActivityConditionVO getConditions() {
        return conditions;
    }

    public void setConditions(ActivityConditionVO conditions) {
        this.conditions = conditions;
    }

    public List<TagVO> getInterestTags() {
        return interestTags;
    }

    public void setInterestTags(List<TagVO> interestTags) {
        this.interestTags = interestTags;
    }

    public List<ActivityAuditVO> getAudits() {
        return audits;
    }

    public void setAudits(List<ActivityAuditVO> audits) {
        this.audits = audits;
    }

    public List<ActivityChangeVO> getChangeLogs() {
        return changeLogs;
    }

    public void setChangeLogs(List<ActivityChangeVO> changeLogs) {
        this.changeLogs = changeLogs;
    }
}

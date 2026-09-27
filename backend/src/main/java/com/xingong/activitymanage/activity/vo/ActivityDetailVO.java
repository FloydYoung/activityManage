package com.xingong.activitymanage.activity.vo;

import java.util.List;

/**
 * 活动详情响应对象（活动基本信息 + 报名条件 + 审核记录）
 */
public class ActivityDetailVO extends ActivityVO {

    private ActivityConditionVO conditions;
    private List<ActivityAuditVO> audits;

    public ActivityConditionVO getConditions() {
        return conditions;
    }

    public void setConditions(ActivityConditionVO conditions) {
        this.conditions = conditions;
    }

    public List<ActivityAuditVO> getAudits() {
        return audits;
    }

    public void setAudits(List<ActivityAuditVO> audits) {
        this.audits = audits;
    }
}

package com.xingong.activitymanage.ai.vo;

import java.util.List;

/**
 * AI 结构化测试输出（与 ai-service ActivityPlan 对齐）。
 *
 * <p>本阶段只用于验证网关结构化输出能力，不代表活动策划业务已经开发。</p>
 */
public class AiActivityPlanVO {

    private String activityName;
    private String activityGoal;
    private String activityDescription;
    private List<String> activityProcess;

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getActivityGoal() {
        return activityGoal;
    }

    public void setActivityGoal(String activityGoal) {
        this.activityGoal = activityGoal;
    }

    public String getActivityDescription() {
        return activityDescription;
    }

    public void setActivityDescription(String activityDescription) {
        this.activityDescription = activityDescription;
    }

    public List<String> getActivityProcess() {
        return activityProcess;
    }

    public void setActivityProcess(List<String> activityProcess) {
        this.activityProcess = activityProcess;
    }
}

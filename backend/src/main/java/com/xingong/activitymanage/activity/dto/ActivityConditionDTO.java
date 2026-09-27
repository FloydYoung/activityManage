package com.xingong.activitymanage.activity.dto;

import java.util.List;

/**
 * 活动报名条件请求（四类条件均可空，空列表表示清除该类条件）
 */
public class ActivityConditionDTO {

    private List<Long> majorIds;
    private List<Long> gradeIds;
    private List<Long> classIds;
    private List<Long> skillIds;

    public List<Long> getMajorIds() {
        return majorIds;
    }

    public void setMajorIds(List<Long> majorIds) {
        this.majorIds = majorIds;
    }

    public List<Long> getGradeIds() {
        return gradeIds;
    }

    public void setGradeIds(List<Long> gradeIds) {
        this.gradeIds = gradeIds;
    }

    public List<Long> getClassIds() {
        return classIds;
    }

    public void setClassIds(List<Long> classIds) {
        this.classIds = classIds;
    }

    public List<Long> getSkillIds() {
        return skillIds;
    }

    public void setSkillIds(List<Long> skillIds) {
        this.skillIds = skillIds;
    }
}

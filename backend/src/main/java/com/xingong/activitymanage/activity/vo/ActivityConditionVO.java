package com.xingong.activitymanage.activity.vo;

import java.util.List;

/**
 * 活动报名条件响应对象
 *
 * <p>同时提供 ID 与名称：名称用于展示（专业/年级/班级的字典查询接口仅 ADMIN 可用，
 * 若由前端拿 ID 反查名称，学生打开活动详情会被 403 打断），ID 保留供条件编辑页回填。</p>
 */
public class ActivityConditionVO {

    private List<Long> majorIds;
    private List<Long> gradeIds;
    private List<Long> classIds;
    private List<Long> skillIds;

    /** 与 majorIds 对应的专业名称，供展示 */
    private List<String> majorNames;
    /** 与 gradeIds 对应的年级名称，供展示 */
    private List<String> gradeNames;
    /** 与 classIds 对应的班级名称，供展示 */
    private List<String> classNames;
    /** 与 skillIds 对应的技能标签名称，供展示 */
    private List<String> skillNames;
    /** 已有技能条件标签明细（含 status），供条件编辑页保留已停用标签 */
    private List<TagVO> skillTagDetails;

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

    public List<String> getMajorNames() {
        return majorNames;
    }

    public void setMajorNames(List<String> majorNames) {
        this.majorNames = majorNames;
    }

    public List<String> getGradeNames() {
        return gradeNames;
    }

    public void setGradeNames(List<String> gradeNames) {
        this.gradeNames = gradeNames;
    }

    public List<String> getClassNames() {
        return classNames;
    }

    public void setClassNames(List<String> classNames) {
        this.classNames = classNames;
    }

    public List<String> getSkillNames() {
        return skillNames;
    }

    public void setSkillNames(List<String> skillNames) {
        this.skillNames = skillNames;
    }

    public List<TagVO> getSkillTagDetails() {
        return skillTagDetails;
    }

    public void setSkillTagDetails(List<TagVO> skillTagDetails) {
        this.skillTagDetails = skillTagDetails;
    }
}

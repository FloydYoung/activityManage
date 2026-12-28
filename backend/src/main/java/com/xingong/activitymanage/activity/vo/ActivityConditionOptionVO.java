package com.xingong.activitymanage.activity.vo;

import com.xingong.activitymanage.system.vo.ClassVO;
import com.xingong.activitymanage.system.vo.GradeVO;
import com.xingong.activitymanage.system.vo.MajorVO;

import java.util.List;

/**
 * 活动条件配置页所需的字典选项
 *
 * <p>专业/年级/班级的字典接口（/api/system/**）仅 ADMIN 可用，负责人打开自己的
 * 活动条件配置页会拿到 403。这里由后端直接下发配置条件所需的选项数据，
 * 既不放开组织管理接口的 ADMIN 权限边界，也保证条件配置页正常加载。</p>
 */
public class ActivityConditionOptionVO {

    private List<MajorVO> majors;
    private List<GradeVO> grades;
    private List<ClassVO> classes;
    /** 技能标签（tag_type = 2） */
    private List<TagVO> skillTags;

    public List<MajorVO> getMajors() {
        return majors;
    }

    public void setMajors(List<MajorVO> majors) {
        this.majors = majors;
    }

    public List<GradeVO> getGrades() {
        return grades;
    }

    public void setGrades(List<GradeVO> grades) {
        this.grades = grades;
    }

    public List<ClassVO> getClasses() {
        return classes;
    }

    public void setClasses(List<ClassVO> classes) {
        this.classes = classes;
    }

    public List<TagVO> getSkillTags() {
        return skillTags;
    }

    public void setSkillTags(List<TagVO> skillTags) {
        this.skillTags = skillTags;
    }
}

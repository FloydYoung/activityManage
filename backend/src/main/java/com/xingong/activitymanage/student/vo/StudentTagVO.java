package com.xingong.activitymanage.student.vo;

import com.xingong.activitymanage.activity.vo.TagVO;

import java.util.List;

/**
 * 学生标签响应对象：按 tag_type 分为兴趣与技能两组。
 */
public class StudentTagVO {

    /** 兴趣标签（tag_type=1） */
    private List<TagVO> interestTags;

    /** 技能标签（tag_type=2） */
    private List<TagVO> skillTags;

    public List<TagVO> getInterestTags() {
        return interestTags;
    }

    public void setInterestTags(List<TagVO> interestTags) {
        this.interestTags = interestTags;
    }

    public List<TagVO> getSkillTags() {
        return skillTags;
    }

    public void setSkillTags(List<TagVO> skillTags) {
        this.skillTags = skillTags;
    }
}

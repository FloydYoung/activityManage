package com.xingong.activitymanage.student.dto;

import java.util.List;

/**
 * 学生标签更新请求体。
 *
 * <p>采用「本人全部标签替换」语义：入参即学生标签的最终状态，未传或传空均视为清空该类型标签。
 * 标签ID 只在此处作为「要关联哪些标签」出现，学生身份一律取自 JWT。</p>
 */
public class StudentTagUpdateDTO {

    /** 兴趣标签ID（tag_type 必须为 1） */
    private List<Long> interestTagIds;

    /** 技能标签ID（tag_type 必须为 2） */
    private List<Long> skillTagIds;

    public List<Long> getInterestTagIds() {
        return interestTagIds;
    }

    public void setInterestTagIds(List<Long> interestTagIds) {
        this.interestTagIds = interestTagIds;
    }

    public List<Long> getSkillTagIds() {
        return skillTagIds;
    }

    public void setSkillTagIds(List<Long> skillTagIds) {
        this.skillTagIds = skillTagIds;
    }
}

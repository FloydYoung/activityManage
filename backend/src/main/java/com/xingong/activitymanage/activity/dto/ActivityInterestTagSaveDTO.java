package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 存量活动 AI 兴趣标签补全后的保存请求。
 *
 * <p>只更新 activity_interest_tag，不修改活动字段与状态。</p>
 */
public class ActivityInterestTagSaveDTO {

    @NotEmpty(message = "请至少选择一个兴趣标签")
    @Size(max = 20, message = "活动兴趣标签不能超过20个")
    private List<Long> interestTagIds;

    public List<Long> getInterestTagIds() {
        return interestTagIds;
    }

    public void setInterestTagIds(List<Long> interestTagIds) {
        this.interestTagIds = interestTagIds;
    }
}

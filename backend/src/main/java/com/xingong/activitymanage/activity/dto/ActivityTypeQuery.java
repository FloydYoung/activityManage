package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 活动类型分页查询条件
 */
public class ActivityTypeQuery extends PageQuery {

    /** 类型名称模糊匹配 */
    private String typeName;

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }
}

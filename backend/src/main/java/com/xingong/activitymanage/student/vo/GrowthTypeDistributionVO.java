package com.xingong.activitymanage.student.vo;

import java.math.BigDecimal;

/**
 * 活动类型参与饼图的一项。
 */
public class GrowthTypeDistributionVO {

    private Long typeId;
    private String typeName;
    private long activityCount;
    private BigDecimal percentage;

    public Long getTypeId() {
        return typeId;
    }

    public void setTypeId(Long typeId) {
        this.typeId = typeId;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public long getActivityCount() {
        return activityCount;
    }

    public void setActivityCount(long activityCount) {
        this.activityCount = activityCount;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }
}

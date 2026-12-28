package com.xingong.activitymanage.student.vo;

/**
 * 活动类型分布项（画像统计 / 推荐的历史偏好都用它）。
 */
public class ActivityTypeCountVO {

    private Long typeId;
    private String typeName;
    private Integer count;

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

    public Integer getCount() {
        return count;
    }

    public void setCount(Integer count) {
        this.count = count;
    }
}

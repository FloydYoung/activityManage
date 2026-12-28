package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 通用「名称 + 数量」统计项。所有数值均来自数据库聚合，不含前端估算。
 */
public class NameValueVO {

    private String name;
    private Long value;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getValue() {
        return value;
    }

    public void setValue(Long value) {
        this.value = value;
    }
}

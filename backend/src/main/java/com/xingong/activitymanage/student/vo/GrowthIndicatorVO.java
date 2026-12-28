package com.xingong.activitymanage.student.vo;

import java.math.BigDecimal;

/**
 * 单个成长指标的计算依据。
 *
 * <p>value 为真实统计值，target 为集中配置的目标值，score 为封顶后的 0～100 分，
 * weight 为归一化后的实际权重（不可用指标已被剔除，剩余指标权重之和为 1）。</p>
 */
public class GrowthIndicatorVO {

    private String name;
    private long value;
    private int target;
    private BigDecimal score;
    private BigDecimal weight;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getValue() {
        return value;
    }

    public void setValue(long value) {
        this.value = value;
    }

    public int getTarget() {
        return target;
    }

    public void setTarget(int target) {
        this.target = target;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }
}

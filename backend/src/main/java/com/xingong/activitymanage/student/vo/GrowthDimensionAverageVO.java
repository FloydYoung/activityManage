package com.xingong.activitymanage.student.vo;

import java.math.BigDecimal;

/**
 * 同年级单维度平均分。
 *
 * <p>只返回聚合值与该维度的有效样本数，不返回任何其他学生的个人记录。</p>
 */
public class GrowthDimensionAverageVO {

    private String code;
    private BigDecimal score;
    private int sampleCount;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public int getSampleCount() {
        return sampleCount;
    }

    public void setSampleCount(int sampleCount) {
        this.sampleCount = sampleCount;
    }
}

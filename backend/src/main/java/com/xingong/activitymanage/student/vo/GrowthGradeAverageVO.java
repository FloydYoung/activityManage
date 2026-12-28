package com.xingong.activitymanage.student.vo;

import java.util.List;

/**
 * 同年级平均结果。
 *
 * <p>available=false 时所有维度平均分必须为 null；sampleCount 是排除当前学生后的
 * 年级有效学生数，各维度 sampleCount 是该维度有有效得分的学生数。</p>
 */
public class GrowthGradeAverageVO {

    private boolean available;
    private int sampleCount;
    private List<GrowthDimensionAverageVO> dimensions;

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public int getSampleCount() {
        return sampleCount;
    }

    public void setSampleCount(int sampleCount) {
        this.sampleCount = sampleCount;
    }

    public List<GrowthDimensionAverageVO> getDimensions() {
        return dimensions;
    }

    public void setDimensions(List<GrowthDimensionAverageVO> dimensions) {
        this.dimensions = dimensions;
    }
}

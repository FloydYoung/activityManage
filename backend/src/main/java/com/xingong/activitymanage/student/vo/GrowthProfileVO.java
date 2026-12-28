package com.xingong.activitymanage.student.vo;

import java.util.List;

/**
 * 校园综合发展画像响应。
 *
 * <p>六个维度分数均为 0～100；score=null 且 available=false 表示该维度没有可靠数据，
 * 不能当成 0 分。dataStatus 取值：AVAILABLE / PARTIAL / EMPTY。</p>
 */
public class GrowthProfileVO {

    private int year;
    private String grade;
    private long totalParticipatedActivities;
    private int activityTypeCount;
    private List<GrowthDimensionVO> dimensions;
    private GrowthGradeAverageVO gradeAverage;
    private List<GrowthTypeDistributionVO> activityTypeDistribution;
    private String dataStatus;

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public long getTotalParticipatedActivities() {
        return totalParticipatedActivities;
    }

    public void setTotalParticipatedActivities(long totalParticipatedActivities) {
        this.totalParticipatedActivities = totalParticipatedActivities;
    }

    public int getActivityTypeCount() {
        return activityTypeCount;
    }

    public void setActivityTypeCount(int activityTypeCount) {
        this.activityTypeCount = activityTypeCount;
    }

    public List<GrowthDimensionVO> getDimensions() {
        return dimensions;
    }

    public void setDimensions(List<GrowthDimensionVO> dimensions) {
        this.dimensions = dimensions;
    }

    public GrowthGradeAverageVO getGradeAverage() {
        return gradeAverage;
    }

    public void setGradeAverage(GrowthGradeAverageVO gradeAverage) {
        this.gradeAverage = gradeAverage;
    }

    public List<GrowthTypeDistributionVO> getActivityTypeDistribution() {
        return activityTypeDistribution;
    }

    public void setActivityTypeDistribution(List<GrowthTypeDistributionVO> activityTypeDistribution) {
        this.activityTypeDistribution = activityTypeDistribution;
    }

    public String getDataStatus() {
        return dataStatus;
    }

    public void setDataStatus(String dataStatus) {
        this.dataStatus = dataStatus;
    }
}

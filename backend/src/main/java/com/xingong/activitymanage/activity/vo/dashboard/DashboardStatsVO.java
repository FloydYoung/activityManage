package com.xingong.activitymanage.activity.vo.dashboard;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 首页统计总览。
 *
 * <p>口径说明（前端必须同步展示，避免把不同指标混为“热度”）：
 * <ul>
 *   <li>当前有效报名 = registration.status = 1 且所属活动未被取消（activity.status != 5）</li>
 *   <li>历史报名记录 = registration 全状态记录数（含已取消活动、已取消/待确认报名）</li>
 *   <li>已签到 = attendance 记录数（不因活动取消而删除）</li>
 *   <li>报名率 = 当前有效报名 / 未取消且设置了人数上限的活动的容量合计</li>
 *   <li>兴趣标签关联 = 学生主动选择的兴趣标签 × 有效报名，可重复计入</li>
 * </ul>
 * 数据库没有浏览、收藏、点击行为，因此不提供“浏览热度”“真实兴趣”等无法证实的指标。</p>
 */
public class DashboardStatsVO {

    /** ALL=全院，MINE=仅本人创建 */
    private String scope;
    private Long totalActivities;
    /** 已发布及之后（2/3/4/6），不含草稿、待审核、已取消 */
    private Long publishedActivities;
    private Long currentRegistrations;
    private Long historicalRegistrations;
    private Long cancelledRegistrations;
    private Long pendingRegistrations;
    /** 当前有效报名涉及的去重学生人数 */
    private Long distinctValidStudents;
    private Long checkedIn;
    private Long limitedCapacity;
    private Double registrationRate;
    private Double attendanceRate;
    private LocalDateTime generatedAt;

    private List<NameValueVO> statusDistribution;
    private List<TypeMetricVO> typeDistribution;
    /** 已发布及之后的活动按类型统计（活动数量） */
    private List<NameValueVO> publishedTypeDistribution;
    private List<NameValueVO> skillTagDistribution;
    private List<NameValueVO> interestRegistration;
    private List<InterestTagVO> interestTagAnalysis;
    /** 学生选择的兴趣标签数量分布：name=标签个数，value=学生人数 */
    private List<NameValueVO> interestTagCountDistribution;
    private List<NameValueVO> majorParticipation;
    private List<NameValueVO> gradeParticipation;
    private List<NameValueVO> classParticipation;
    private List<StudentRankVO> studentRanking;
    private List<HotActivityVO> hotByRegistration;
    private List<HotActivityVO> hotByCheckIn;
    private List<TrendItemVO> trend;
    private Integer trendYear;
    private List<HeatmapItemVO> heatmap;

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }

    public Long getTotalActivities() {
        return totalActivities;
    }

    public void setTotalActivities(Long totalActivities) {
        this.totalActivities = totalActivities;
    }

    public Long getCurrentRegistrations() {
        return currentRegistrations;
    }

    public void setCurrentRegistrations(Long currentRegistrations) {
        this.currentRegistrations = currentRegistrations;
    }

    public Long getHistoricalRegistrations() {
        return historicalRegistrations;
    }

    public void setHistoricalRegistrations(Long historicalRegistrations) {
        this.historicalRegistrations = historicalRegistrations;
    }

    public Long getCheckedIn() {
        return checkedIn;
    }

    public void setCheckedIn(Long checkedIn) {
        this.checkedIn = checkedIn;
    }

    public Long getLimitedCapacity() {
        return limitedCapacity;
    }

    public void setLimitedCapacity(Long limitedCapacity) {
        this.limitedCapacity = limitedCapacity;
    }

    public Double getRegistrationRate() {
        return registrationRate;
    }

    public void setRegistrationRate(Double registrationRate) {
        this.registrationRate = registrationRate;
    }

    public Double getAttendanceRate() {
        return attendanceRate;
    }

    public void setAttendanceRate(Double attendanceRate) {
        this.attendanceRate = attendanceRate;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(LocalDateTime generatedAt) {
        this.generatedAt = generatedAt;
    }

    public List<NameValueVO> getStatusDistribution() {
        return statusDistribution;
    }

    public void setStatusDistribution(List<NameValueVO> statusDistribution) {
        this.statusDistribution = statusDistribution;
    }

    public List<TypeMetricVO> getTypeDistribution() {
        return typeDistribution;
    }

    public void setTypeDistribution(List<TypeMetricVO> typeDistribution) {
        this.typeDistribution = typeDistribution;
    }

    public List<NameValueVO> getSkillTagDistribution() {
        return skillTagDistribution;
    }

    public void setSkillTagDistribution(List<NameValueVO> skillTagDistribution) {
        this.skillTagDistribution = skillTagDistribution;
    }

    public List<NameValueVO> getInterestRegistration() {
        return interestRegistration;
    }

    public void setInterestRegistration(List<NameValueVO> interestRegistration) {
        this.interestRegistration = interestRegistration;
    }

    public List<NameValueVO> getMajorParticipation() {
        return majorParticipation;
    }

    public void setMajorParticipation(List<NameValueVO> majorParticipation) {
        this.majorParticipation = majorParticipation;
    }

    public List<NameValueVO> getGradeParticipation() {
        return gradeParticipation;
    }

    public void setGradeParticipation(List<NameValueVO> gradeParticipation) {
        this.gradeParticipation = gradeParticipation;
    }

    public List<NameValueVO> getClassParticipation() {
        return classParticipation;
    }

    public void setClassParticipation(List<NameValueVO> classParticipation) {
        this.classParticipation = classParticipation;
    }

    public List<StudentRankVO> getStudentRanking() {
        return studentRanking;
    }

    public void setStudentRanking(List<StudentRankVO> studentRanking) {
        this.studentRanking = studentRanking;
    }

    public List<TrendItemVO> getTrend() {
        return trend;
    }

    public void setTrend(List<TrendItemVO> trend) {
        this.trend = trend;
    }

    public List<HeatmapItemVO> getHeatmap() {
        return heatmap;
    }

    public void setHeatmap(List<HeatmapItemVO> heatmap) {
        this.heatmap = heatmap;
    }

    public Long getPublishedActivities() {
        return publishedActivities;
    }

    public void setPublishedActivities(Long publishedActivities) {
        this.publishedActivities = publishedActivities;
    }

    public Long getCancelledRegistrations() {
        return cancelledRegistrations;
    }

    public void setCancelledRegistrations(Long cancelledRegistrations) {
        this.cancelledRegistrations = cancelledRegistrations;
    }

    public Long getPendingRegistrations() {
        return pendingRegistrations;
    }

    public void setPendingRegistrations(Long pendingRegistrations) {
        this.pendingRegistrations = pendingRegistrations;
    }

    public Long getDistinctValidStudents() {
        return distinctValidStudents;
    }

    public void setDistinctValidStudents(Long distinctValidStudents) {
        this.distinctValidStudents = distinctValidStudents;
    }

    public List<NameValueVO> getPublishedTypeDistribution() {
        return publishedTypeDistribution;
    }

    public void setPublishedTypeDistribution(List<NameValueVO> publishedTypeDistribution) {
        this.publishedTypeDistribution = publishedTypeDistribution;
    }

    public List<InterestTagVO> getInterestTagAnalysis() {
        return interestTagAnalysis;
    }

    public void setInterestTagAnalysis(List<InterestTagVO> interestTagAnalysis) {
        this.interestTagAnalysis = interestTagAnalysis;
    }

    public List<NameValueVO> getInterestTagCountDistribution() {
        return interestTagCountDistribution;
    }

    public void setInterestTagCountDistribution(List<NameValueVO> interestTagCountDistribution) {
        this.interestTagCountDistribution = interestTagCountDistribution;
    }

    public List<HotActivityVO> getHotByRegistration() {
        return hotByRegistration;
    }

    public void setHotByRegistration(List<HotActivityVO> hotByRegistration) {
        this.hotByRegistration = hotByRegistration;
    }

    public List<HotActivityVO> getHotByCheckIn() {
        return hotByCheckIn;
    }

    public void setHotByCheckIn(List<HotActivityVO> hotByCheckIn) {
        this.hotByCheckIn = hotByCheckIn;
    }

    public Integer getTrendYear() {
        return trendYear;
    }

    public void setTrendYear(Integer trendYear) {
        this.trendYear = trendYear;
    }
}

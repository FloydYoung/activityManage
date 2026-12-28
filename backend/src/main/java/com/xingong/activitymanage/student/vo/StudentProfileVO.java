package com.xingong.activitymanage.student.vo;

import com.xingong.activitymanage.activity.vo.TagVO;

import java.util.List;

/**
 * 学生画像（实时聚合查询结果，不落库）。
 *
 * <p>所有集合字段在无数据时返回空数组、所有计数在无数据时返回 0，避免前端拿到 null 报错。</p>
 */
public class StudentProfileVO {

    // ---------- 1. 基础信息 ----------
    private String studentNo;
    private String studentName;
    private String majorName;
    private String gradeName;
    private String className;

    // ---------- 2. 兴趣标签 ----------
    private List<TagVO> interestTags;

    // ---------- 3. 技能标签 ----------
    private List<TagVO> skillTags;

    // ---------- 4. 历史参与统计 ----------
    /** 有效报名（status=1）的活动数量 */
    private int registeredCount;
    /** 已结束（status=4）活动的数量 */
    private int completedCount;
    /** 已签到活动数量 */
    private int checkedInCount;
    /** 已结束活动的类型分布 */
    private List<ActivityTypeCountVO> typeDistribution;

    // ---------- 5. 评价信息 ----------
    /** 已评价数量 */
    private int evaluationCount;
    /** 平均评分（无评价时为 0） */
    private double averageRating;

    // ---------- 6. 课表状态 ----------
    /** 是否已导入课表 */
    private boolean hasSchedule;

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }

    public String getGradeName() {
        return gradeName;
    }

    public void setGradeName(String gradeName) {
        this.gradeName = gradeName;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public List<TagVO> getInterestTags() {
        return interestTags;
    }

    public void setInterestTags(List<TagVO> interestTags) {
        this.interestTags = interestTags;
    }

    public List<TagVO> getSkillTags() {
        return skillTags;
    }

    public void setSkillTags(List<TagVO> skillTags) {
        this.skillTags = skillTags;
    }

    public int getRegisteredCount() {
        return registeredCount;
    }

    public void setRegisteredCount(int registeredCount) {
        this.registeredCount = registeredCount;
    }

    public int getCompletedCount() {
        return completedCount;
    }

    public void setCompletedCount(int completedCount) {
        this.completedCount = completedCount;
    }

    public int getCheckedInCount() {
        return checkedInCount;
    }

    public void setCheckedInCount(int checkedInCount) {
        this.checkedInCount = checkedInCount;
    }

    public List<ActivityTypeCountVO> getTypeDistribution() {
        return typeDistribution;
    }

    public void setTypeDistribution(List<ActivityTypeCountVO> typeDistribution) {
        this.typeDistribution = typeDistribution;
    }

    public int getEvaluationCount() {
        return evaluationCount;
    }

    public void setEvaluationCount(int evaluationCount) {
        this.evaluationCount = evaluationCount;
    }

    public double getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(double averageRating) {
        this.averageRating = averageRating;
    }

    public boolean isHasSchedule() {
        return hasSchedule;
    }

    public void setHasSchedule(boolean hasSchedule) {
        this.hasSchedule = hasSchedule;
    }
}

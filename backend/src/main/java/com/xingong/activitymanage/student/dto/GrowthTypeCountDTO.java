package com.xingong.activitymanage.student.dto;

/**
 * 成长画像活动类型计数（个人参与 / 年度可参与机会 / 年级内单个学生）。
 */
public class GrowthTypeCountDTO {

    private Long studentId;
    private Long typeId;
    private String typeCode;
    private String typeName;
    private long activityCount;

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Long getTypeId() {
        return typeId;
    }

    public void setTypeId(Long typeId) {
        this.typeId = typeId;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public void setTypeCode(String typeCode) {
        this.typeCode = typeCode;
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
}

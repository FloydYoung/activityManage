package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 学生报名排行项（按当前有效报名数降序，最多返回 10 名）。
 */
public class StudentRankVO {

    private String name;
    private String studentNo;
    private String majorName;
    private Long value;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }

    public Long getValue() {
        return value;
    }

    public void setValue(Long value) {
        this.value = value;
    }
}

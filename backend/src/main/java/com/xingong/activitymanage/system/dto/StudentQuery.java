package com.xingong.activitymanage.system.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 学生分页查询条件
 */
public class StudentQuery extends PageQuery {

    /** 按专业过滤 */
    private Long majorId;

    /** 按年级过滤 */
    private Long gradeId;

    /** 按班级过滤 */
    private Long classId;

    /** 关键字：学号/姓名/账号模糊匹配 */
    private String keyword;

    public Long getMajorId() {
        return majorId;
    }

    public void setMajorId(Long majorId) {
        this.majorId = majorId;
    }

    public Long getGradeId() {
        return gradeId;
    }

    public void setGradeId(Long gradeId) {
        this.gradeId = gradeId;
    }

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}

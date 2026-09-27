package com.xingong.activitymanage.schedule.parser;

import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;

import java.util.List;

/**
 * 课表 HTML 解析结果（课程与错误均未绑定 studentId / importId，由 Service 回填）。
 */
public class ScheduleParseResult {

    /** 顶部元信息：学号 */
    private String studentNo;
    /** 顶部元信息：学生姓名 */
    private String studentName;
    /** 顶部元信息：所属班级 */
    private String className;
    /** 顶部元信息：学年学期 */
    private String semester;
    /** 成功解析的标准课程（未含 studentId/importId） */
    private List<ScheduleCourse> courses;
    /** 逐单元格错误（未含 importId） */
    private List<ScheduleImportError> errors;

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

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getSemester() {
        return semester;
    }

    public void setSemester(String semester) {
        this.semester = semester;
    }

    public List<ScheduleCourse> getCourses() {
        return courses;
    }

    public void setCourses(List<ScheduleCourse> courses) {
        this.courses = courses;
    }

    public List<ScheduleImportError> getErrors() {
        return errors;
    }

    public void setErrors(List<ScheduleImportError> errors) {
        this.errors = errors;
    }
}

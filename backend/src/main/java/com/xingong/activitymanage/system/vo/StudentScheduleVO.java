package com.xingong.activitymanage.system.vo;

import com.xingong.activitymanage.schedule.entity.ScheduleCourse;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 学生综合档案：课表信息。
 *
 * <p>imported=false 表示该学生从未导入课表；imported=true 但课程为空时，
 * 表示已导入但未解析出有效课程，两者在前端需要区分展示。</p>
 */
public class StudentScheduleVO {

    private boolean imported;
    /** 最近一次导入状态：0=待处理，1=处理中，2=成功，3=部分成功，4=失败 */
    private Integer importStatus;
    /** 最近一次导入时间 */
    private LocalDateTime importedAt;
    /** 最近一次导入的课程数（成功解析数） */
    private Integer courseCount;
    private List<ScheduleCourse> courses;

    public boolean isImported() {
        return imported;
    }

    public void setImported(boolean imported) {
        this.imported = imported;
    }

    public Integer getImportStatus() {
        return importStatus;
    }

    public void setImportStatus(Integer importStatus) {
        this.importStatus = importStatus;
    }

    public LocalDateTime getImportedAt() {
        return importedAt;
    }

    public void setImportedAt(LocalDateTime importedAt) {
        this.importedAt = importedAt;
    }

    public Integer getCourseCount() {
        return courseCount;
    }

    public void setCourseCount(Integer courseCount) {
        this.courseCount = courseCount;
    }

    public List<ScheduleCourse> getCourses() {
        return courses;
    }

    public void setCourses(List<ScheduleCourse> courses) {
        this.courses = courses;
    }
}

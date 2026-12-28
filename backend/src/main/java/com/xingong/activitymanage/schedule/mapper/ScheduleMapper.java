package com.xingong.activitymanage.schedule.mapper;

import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImport;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 课表 Mapper（schedule_import / schedule_course / schedule_import_error）
 */
@Mapper
public interface ScheduleMapper {

    // ---------- 导入记录 ----------
    int insertImport(ScheduleImport scheduleImport);

    ScheduleImport selectImportById(@Param("id") Long id);

    /** 学生最近一次课表导入记录（用于区分“未导入”和“已导入但无课程”） */
    ScheduleImport selectLatestImportByStudentId(@Param("studentId") Long studentId);

    // ---------- 课程 ----------
    int insertCourseBatch(@Param("courses") List<ScheduleCourse> courses);

    int deleteCoursesByStudentId(@Param("studentId") Long studentId);

    List<ScheduleCourse> selectCoursesByStudentId(@Param("studentId") Long studentId);

    // ---------- 导入错误 ----------
    int insertErrorBatch(@Param("errors") List<ScheduleImportError> errors);

    List<ScheduleImportError> selectErrorsByImportId(@Param("importId") Long importId);
}

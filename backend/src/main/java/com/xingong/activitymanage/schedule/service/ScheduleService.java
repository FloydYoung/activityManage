package com.xingong.activitymanage.schedule.service;

import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import com.xingong.activitymanage.schedule.vo.ScheduleImportVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 课表服务
 */
public interface ScheduleService {

    /** 导入学生课表（HTML 格式，重复导入整体替换旧课表） */
    ScheduleImportVO importSchedule(MultipartFile file);

    /** 查询当前学生的标准课程 */
    List<ScheduleCourse> getMySchedule();

    /** 查询某次导入的逐单元格错误明细（仅限本人导入记录） */
    List<ScheduleImportError> listImportErrors(Long importId);
}

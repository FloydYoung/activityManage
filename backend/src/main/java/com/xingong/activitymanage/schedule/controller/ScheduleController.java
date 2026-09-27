package com.xingong.activitymanage.schedule.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import com.xingong.activitymanage.schedule.service.ScheduleService;
import com.xingong.activitymanage.schedule.vo.ScheduleImportVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 学生课表接口
 */
@RestController
@RequestMapping("/api/student/schedule")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    /** 导入课表（multipart 字段名 file，不接收 studentId） */
    @PostMapping("/import")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<ScheduleImportVO> importSchedule(@RequestParam("file") MultipartFile file) {
        return Result.success(scheduleService.importSchedule(file));
    }

    /** 查询当前学生的标准课程 */
    @GetMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<List<ScheduleCourse>> getMySchedule() {
        return Result.success(scheduleService.getMySchedule());
    }

    /** 查询某次导入的逐单元格错误明细（仅限本人导入记录） */
    @GetMapping("/import/{importId}/errors")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<List<ScheduleImportError>> importErrors(@PathVariable Long importId) {
        return Result.success(scheduleService.listImportErrors(importId));
    }
}

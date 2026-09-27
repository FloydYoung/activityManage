package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.AttendanceManualDTO;
import com.xingong.activitymanage.activity.dto.AttendanceQuery;
import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.vo.AttendanceCandidateVO;
import com.xingong.activitymanage.activity.vo.AttendanceStatsVO;
import com.xingong.activitymanage.activity.vo.AttendanceVO;
import com.xingong.activitymanage.activity.vo.MyAttendanceVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 活动签到接口
 */
@RestController
@RequestMapping("/api/activity/{activityId}/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    /** 代签到候选查询：负责人按学号/姓名搜索本活动有效报名学生 */
    @GetMapping("/candidates")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<List<AttendanceCandidateVO>> candidates(@PathVariable Long activityId,
                                                          @RequestParam(required = false) String keyword) {
        return Result.success(attendanceService.listCandidates(activityId, keyword));
    }

    /** 负责人代签到 */
    @PostMapping("/manual")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> manualSignIn(@PathVariable Long activityId,
                                     @Valid @RequestBody AttendanceManualDTO dto) {
        attendanceService.manualSignIn(activityId, dto.getRegistrationId());
        return Result.success();
    }

    /** 查询本人签到状态 */
    @GetMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<MyAttendanceVO> getMy(@PathVariable Long activityId) {
        return Result.success(attendanceService.getMy(activityId));
    }

    /** 签到名单分页查询（管理员/活动负责人） */
    @GetMapping("/page")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<PageResult<AttendanceVO>> page(@PathVariable Long activityId, AttendanceQuery query) {
        query.setActivityId(activityId);
        return Result.success(attendanceService.page(query));
    }

    /** 签到统计（管理员/活动负责人） */
    @GetMapping("/stats")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<AttendanceStatsVO> stats(@PathVariable Long activityId) {
        return Result.success(attendanceService.stats(activityId));
    }
}

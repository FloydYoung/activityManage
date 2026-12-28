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
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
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
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<List<AttendanceCandidateVO>> candidates(@PathVariable Long activityId,
                                                          @RequestParam(required = false) String keyword) {
        return Result.success(attendanceService.listCandidates(activityId, keyword));
    }

    /** 负责人代签到 */
    @PostMapping("/manual")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> manualSignIn(@PathVariable Long activityId,
                                     @Valid @RequestBody AttendanceManualDTO dto) {
        attendanceService.manualSignIn(activityId, dto.getRegistrationId(), dto.getReason());
        return Result.success();
    }

    /** 授权修正错误签到（删除签到记录并写入操作日志） */
    @DeleteMapping("/{registrationId}")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> revokeSignIn(@PathVariable Long activityId,
                                     @PathVariable Long registrationId,
                                     @RequestParam(required = false) String reason) {
        attendanceService.revokeSignIn(activityId, registrationId, reason);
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
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<PageResult<AttendanceVO>> page(@PathVariable Long activityId, AttendanceQuery query) {
        query.setActivityId(activityId);
        return Result.success(attendanceService.page(query));
    }

    /** 签到统计（管理员/活动负责人） */
    @GetMapping("/stats")
    @com.xingong.activitymanage.common.annotation.RequiresPermission("attendance:view")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<AttendanceStatsVO> stats(@PathVariable Long activityId) {
        return Result.success(attendanceService.stats(activityId));
    }

    /** 导出真实签到记录（管理员/活动负责人，权限与签到名单一致） */
    @GetMapping("/export")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public ResponseEntity<byte[]> export(@PathVariable Long activityId) {
        List<AttendanceVO> rows = attendanceService.listForExport(activityId);
        if (rows.isEmpty()) {
            throw new BusinessException("该活动暂无签到记录");
        }
        List<Object[]> data = new ArrayList<>(rows.size());
        for (AttendanceVO row : rows) {
            data.add(new Object[]{
                    row.getActivityId(),
                    row.getActivityName(),
                    row.getId(),
                    row.getRegistrationId(),
                    row.getStudentName(),
                    row.getStudentNo(),
                    row.getClassName(),
                    ExcelExportUtils.formatTime(row.getCheckTime())
            });
        }
        return ExcelExportUtils.xlsx("签到记录", EXPORT_HEADERS, data,
                "活动签到记录", "activity-attendance.xlsx");
    }

    private static final String[] EXPORT_HEADERS = {
            "活动ID", "活动名称", "签到记录ID", "报名记录ID", "姓名", "学号", "班级", "签到时间"
    };
}

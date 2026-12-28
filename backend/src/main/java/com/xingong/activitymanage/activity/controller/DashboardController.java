package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.DashboardService;
import com.xingong.activitymanage.activity.vo.dashboard.DashboardStatsVO;
import com.xingong.activitymanage.activity.vo.dashboard.HeatmapItemVO;
import com.xingong.activitymanage.activity.vo.dashboard.HotActivityVO;
import com.xingong.activitymanage.activity.vo.dashboard.InterestTagVO;
import com.xingong.activitymanage.activity.vo.dashboard.NameValueVO;
import com.xingong.activitymanage.activity.vo.dashboard.StudentRankVO;
import com.xingong.activitymanage.activity.vo.dashboard.TrendItemVO;
import com.xingong.activitymanage.activity.vo.dashboard.TypeMetricVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 首页统计接口。STUDENT 不开放（学生首页使用推荐/我的活动数据）。
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.WorkspaceService workspaceService;

    @GetMapping("/workspace")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> workspace(){
        return Result.success(workspaceService.load());
    }

    @GetMapping("/stats")
    @RequiresRole({Constants.ROLE_ACTIVITY_OWNER})
    public Result<DashboardStatsVO> stats(@RequestParam(required = false) Integer year) {
        return Result.success(dashboardService.stats(year));
    }

    /**
     * 导出首页已展示的统计结果（不新增任何指标）。
     * 数据范围与统计接口一致：管理员=全院，负责人=本人创建。
     */
    @GetMapping("/export")
    @RequiresRole({Constants.ROLE_ACTIVITY_OWNER})
    public ResponseEntity<byte[]> export(@RequestParam(required = false) Integer year) {
        DashboardStatsVO stats = dashboardService.stats(year);
        if (stats.getTotalActivities() == null || stats.getTotalActivities() == 0) {
            throw new BusinessException("当前统计范围内没有可导出的数据");
        }
        List<Object[]> rows = new ArrayList<>();
        String scope = "MINE".equals(stats.getScope()) ? "仅本人创建的活动" : "全院全部活动";

        rows.add(row("总览", "活动总数", stats.getTotalActivities(), "统计范围：" + scope));
        rows.add(row("总览", "已发布及之后活动数", stats.getPublishedActivities(),
                "活动状态为已发布/进行中/已结束/已归档，不含草稿、待审核、已取消"));
        rows.add(row("总览", "当前有效报名", stats.getCurrentRegistrations(), "报名状态为「已报名」且活动未取消"));
        rows.add(row("总览", "历史报名记录", stats.getHistoricalRegistrations(), "含已取消、待确认等全部状态"));
        rows.add(row("总览", "已取消报名", stats.getCancelledRegistrations(), "报名状态为「已取消」"));
        rows.add(row("总览", "待确认报名", stats.getPendingRegistrations(), "报名状态为「待确认」"));
        rows.add(row("总览", "有效报名去重学生数", stats.getDistinctValidStudents(),
                "当前有效报名涉及的去重学生人数（不含已取消活动），不是报名记录数"));
        rows.add(row("总览", "已签到", stats.getCheckedIn(), "签到记录总数"));
        rows.add(row("总览", "有限容量合计", stats.getLimitedCapacity(), "设置了人数上限的活动容量合计"));
        rows.add(row("总览", "报名率", percent(stats.getRegistrationRate()), "当前有效报名 ÷ 未取消活动的有限容量"));
        rows.add(row("总览", "签到率", percent(stats.getAttendanceRate()), "已签到 ÷ 当前有效报名（不含已取消活动）"));
        rows.add(row("总览", "统计时间",
                stats.getGeneratedAt() == null ? "" : stats.getGeneratedAt().format(EXPORT_TIME),
                "数据生成时间"));

        for (NameValueVO item : safe(stats.getStatusDistribution())) {
            rows.add(row("活动状态分布", item.getName(), item.getValue(), "活动数"));
        }
        for (NameValueVO item : safe(stats.getPublishedTypeDistribution())) {
            rows.add(row("已发布活动类型分布", item.getName(), item.getValue(),
                    "活动数，仅统计已发布及之后（不含草稿/待审核/已取消）"));
        }
        for (TypeMetricVO item : safe(stats.getTypeDistribution())) {
            rows.add(row("活动类型分布", item.getName(), item.getRegistrationCount(),
                    "活动数 " + nvl(item.getActivityCount()) + " 个 · 有效报名不含已取消活动 · 签到 " + nvl(item.getCheckedInCount()) + " 人"));
        }
        for (NameValueVO item : safe(stats.getSkillTagDistribution())) {
            rows.add(row("技能标签活动数", item.getName(), item.getValue(), "配置该技能条件的活动数"));
        }
        for (NameValueVO item : safe(stats.getInterestRegistration())) {
            rows.add(row("兴趣标签关联报名", item.getName(), item.getValue(), "人次，不含已取消活动；一个学生多个兴趣会重复计入"));
        }
        for (InterestTagVO item : safe(stats.getInterestTagAnalysis())) {
            rows.add(row("兴趣标签参与分析", item.getName(), item.getStudentCount(),
                    "其中参与学生 " + nvl(item.getParticipatingStudentCount()) + " 人 · 有效报名 "
                            + nvl(item.getRegistrationCount()) + " 人次（不含已取消活动，去重学生 / 报名人次）"));
        }
        for (NameValueVO item : safe(stats.getInterestTagCountDistribution())) {
            rows.add(row("学生兴趣标签数量分布", item.getName() + " 个标签", item.getValue(), "学生人数"));
        }
        for (NameValueVO item : safe(stats.getMajorParticipation())) {
            rows.add(row("专业参与人数", item.getName(), item.getValue(), "有有效报名的去重学生人数（不含已取消活动）"));
        }
        for (NameValueVO item : safe(stats.getGradeParticipation())) {
            rows.add(row("年级参与人数", item.getName(), item.getValue(), "有有效报名的去重学生人数（不含已取消活动）"));
        }
        for (NameValueVO item : safe(stats.getClassParticipation())) {
            rows.add(row("班级参与人数", item.getName(), item.getValue(), "有有效报名的去重学生人数（不含已取消活动）"));
        }
        for (StudentRankVO item : safe(stats.getStudentRanking())) {
            String extra = String.join(" · ", nonBlank(item.getStudentNo(), item.getMajorName()));
            rows.add(row("学生报名人数排行", item.getName(), item.getValue(), extra));
        }
        for (HotActivityVO item : safe(stats.getHotByRegistration())) {
            rows.add(row("热门活动（按有效报名）", item.getActivityName(), item.getRegistrationCount(),
                    "类型 " + text(item.getTypeName()) + " · 签到 " + nvl(item.getCheckedInCount())
                            + " 人 · " + statusName(item.getStatus())));
        }
        for (HotActivityVO item : safe(stats.getHotByCheckIn())) {
            rows.add(row("热门活动（按实际签到）", item.getActivityName(), item.getCheckedInCount(),
                    "类型 " + text(item.getTypeName()) + " · 有效报名 " + nvl(item.getRegistrationCount())
                            + " 人 · " + statusName(item.getStatus())));
        }
        for (TrendItemVO item : safe(stats.getTrend())) {
            rows.add(row("月度趋势", item.getMonth(), item.getActivityCount(),
                    "新增报名记录 " + nvl(item.getRegistrationCount()) + " 条 · 实际签到 "
                            + nvl(item.getCheckedInCount()) + " 人次"));
        }
        for (HeatmapItemVO item : safe(stats.getHeatmap())) {
            rows.add(row("报名时间分布", weekday(item.getWeekday()) + " " + slot(item.getSlot()),
                    item.getValue(), "最近 30 天新增报名记录（星期 × 时段）"));
        }

        return ExcelExportUtils.xlsx("活动统计", EXPORT_HEADERS, rows,
                "活动统计", "activity-stats.xlsx");
    }

    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String[] EXPORT_HEADERS = {"分类", "项目", "数值", "补充说明"};

    private static Object[] row(String category, String item, Object value, String note) {
        return new Object[]{category, item, value, note};
    }

    private static String percent(Double value) {
        return String.format("%.1f%%", value == null ? 0.0 : value);
    }

    private static long nvl(Long value) {
        return value == null ? 0L : value;
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? "未分类" : value;
    }

    private static String statusName(Integer status) {
        if (status == null) {
            return "未知状态";
        }
        return switch (status) {
            case 2 -> "已发布";
            case 3 -> "进行中";
            case 4 -> "已结束";
            case 6 -> "已归档";
            default -> "状态" + status;
        };
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String weekday(Integer value) {
        if (value == null || value < 1 || value > 7) {
            return "未知";
        }
        return new String[]{"周一", "周二", "周三", "周四", "周五", "周六", "周日"}[value - 1];
    }

    private static String slot(Integer value) {
        if (value == null || value < 0 || value > 2) {
            return "未知时段";
        }
        return new String[]{"上午", "下午", "晚上"}[value];
    }

    private static List<String> nonBlank(String... values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value);
            }
        }
        return result;
    }
}

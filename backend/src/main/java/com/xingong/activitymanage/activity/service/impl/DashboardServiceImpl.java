package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.mapper.DashboardMapper;
import com.xingong.activitymanage.activity.service.DashboardService;
import com.xingong.activitymanage.activity.vo.dashboard.DashboardStatsVO;
import com.xingong.activitymanage.activity.vo.dashboard.TrendItemVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 首页统计实现。
 *
 * <p>只使用数据库中含义明确的字段：活动、报名记录、签到、学生主动标签、组织架构。
 * 项目没有浏览/收藏/点击埋点，因此不存在“浏览热度”“真实兴趣”等指标，本服务不生成。</p>
 */
@Service
public class DashboardServiceImpl implements DashboardService {

    private static final int TREND_MONTHS = 12;
    private static final int HEATMAP_DAYS = 30;
    private static final int MIN_YEAR = 2000;
    private static final int MAX_YEAR = 2100;

    private final DashboardMapper dashboardMapper;

    public DashboardServiceImpl(DashboardMapper dashboardMapper) {
        this.dashboardMapper = dashboardMapper;
    }

    @Override
    public DashboardStatsVO stats(Integer year) {
        int trendYear = resolveYear(year);
        if (!SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER))
            throw new BusinessException(403, "请使用当前工作空间的统计");
        var ctx = SecurityUtils.getLoginUser().getOrganizationContext();
        var owner = new DashboardMapper.OwnerScope(SecurityUtils.getUserId(),
                ctx != null && ctx.currentRoles().contains(Constants.ROLE_ACTIVITY_OWNER) ? ctx.currentOrganizationId() : null);
        String scope = "MINE";

        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setScope(scope);
        vo.setGeneratedAt(LocalDateTime.now());

        vo.setTotalActivities(dashboardMapper.countActivities(owner));
        vo.setPublishedActivities(dashboardMapper.countPublishedActivities(owner));
        vo.setCurrentRegistrations(dashboardMapper.countValidRegistrations(owner));
        vo.setHistoricalRegistrations(dashboardMapper.countRegistrations(owner, null));
        vo.setCancelledRegistrations(dashboardMapper.countRegistrations(owner, 0));
        vo.setPendingRegistrations(dashboardMapper.countRegistrations(owner, 2));
        vo.setDistinctValidStudents(dashboardMapper.countDistinctValidStudents(owner));
        vo.setCheckedIn(dashboardMapper.countCheckedIn(owner));
        vo.setLimitedCapacity(dashboardMapper.sumLimitedCapacity(owner));
        vo.setRegistrationRate(percent(vo.getCurrentRegistrations(), vo.getLimitedCapacity()));
        vo.setAttendanceRate(percent(vo.getCheckedIn(), vo.getCurrentRegistrations()));

        vo.setStatusDistribution(emptyIfNull(dashboardMapper.selectStatusDistribution(owner)));
        vo.setTypeDistribution(emptyIfNull(dashboardMapper.selectTypeDistribution(owner)));
        vo.setPublishedTypeDistribution(emptyIfNull(dashboardMapper.selectPublishedTypeDistribution(owner)));
        vo.setSkillTagDistribution(emptyIfNull(dashboardMapper.selectSkillTagDistribution(owner)));
        vo.setInterestRegistration(emptyIfNull(dashboardMapper.selectInterestRegistration(owner)));
        vo.setInterestTagAnalysis(emptyIfNull(dashboardMapper.selectInterestTagAnalysis(owner)));
        vo.setInterestTagCountDistribution(
                emptyIfNull(dashboardMapper.selectInterestTagCountDistribution(owner)));
        vo.setMajorParticipation(emptyIfNull(dashboardMapper.selectMajorParticipation(owner)));
        vo.setGradeParticipation(emptyIfNull(dashboardMapper.selectGradeParticipation(owner)));
        vo.setClassParticipation(emptyIfNull(dashboardMapper.selectClassParticipation(owner)));
        vo.setStudentRanking(emptyIfNull(dashboardMapper.selectStudentRanking(owner)));
        vo.setHotByRegistration(emptyIfNull(dashboardMapper.selectHotActivitiesByRegistration(owner)));
        vo.setHotByCheckIn(emptyIfNull(dashboardMapper.selectHotActivitiesByCheckIn(owner)));

        YearMonth first = YearMonth.of(trendYear, 1);
        LocalDateTime trendSince = first.atDay(1).atStartOfDay();
        LocalDateTime trendUntil = first.plusYears(1).atDay(1).atStartOfDay();
        vo.setTrend(buildTrend(
                dashboardMapper.selectActivityTrend(owner, trendSince, trendUntil),
                dashboardMapper.selectRegistrationTrend(owner, trendSince, trendUntil),
                dashboardMapper.selectCheckInTrend(owner, trendSince, trendUntil),
                first));
        vo.setTrendYear(trendYear);

        LocalDateTime heatmapSince = LocalDate.now().minusDays(HEATMAP_DAYS - 1L).atStartOfDay();
        vo.setHeatmap(emptyIfNull(dashboardMapper.selectRegistrationHeatmap(owner, heatmapSince)));
        return vo;
    }

    private int resolveYear(Integer year) {
        if (year == null) {
            return LocalDate.now().getYear();
        }
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new BusinessException("统计年份不合法，应为 " + MIN_YEAR + "~" + MAX_YEAR);
        }
        return year;
    }

    /** 合并活动新增、报名新增、实际签到三条月度序列，并补齐 0 值月份，避免图表断档 */
    private List<TrendItemVO> buildTrend(List<TrendItemVO> activities, List<TrendItemVO> registrations,
                                         List<TrendItemVO> checkIns, YearMonth first) {
        Map<String, TrendItemVO> merged = new LinkedHashMap<>();
        for (int i = 0; i < TREND_MONTHS; i++) {
            String month = first.plusMonths(i).toString();
            TrendItemVO item = new TrendItemVO();
            item.setMonth(month);
            item.setActivityCount(0L);
            item.setRegistrationCount(0L);
            item.setCheckedInCount(0L);
            merged.put(month, item);
        }
        for (TrendItemVO item : emptyIfNull(activities)) {
            TrendItemVO target = merged.get(item.getMonth());
            if (target != null) {
                target.setActivityCount(nvl(item.getActivityCount()));
            }
        }
        for (TrendItemVO item : emptyIfNull(registrations)) {
            TrendItemVO target = merged.get(item.getMonth());
            if (target != null) {
                target.setRegistrationCount(nvl(item.getRegistrationCount()));
            }
        }
        for (TrendItemVO item : emptyIfNull(checkIns)) {
            TrendItemVO target = merged.get(item.getMonth());
            if (target != null) {
                target.setCheckedInCount(nvl(item.getCheckedInCount()));
            }
        }
        return new ArrayList<>(merged.values());
    }

    /** 百分比保留 1 位小数；分母为 0 时返回 0，避免除零和 NaN */
    private double percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0.0;
        }
        return Math.round(numerator * 1000.0 / denominator) / 10.0;
    }

    private long nvl(Long value) {
        return value == null ? 0L : value;
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }
}

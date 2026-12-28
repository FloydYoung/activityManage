package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.vo.dashboard.DashboardStatsVO;

/**
 * 首页真实数据统计（ADMIN 全院 / ACTIVITY_OWNER 仅本人创建）。
 */
public interface DashboardService {

    /**
     * @param year 月度趋势所属年份；null 表示当前年份，合法范围 2000~2100
     */
    DashboardStatsVO stats(Integer year);
}

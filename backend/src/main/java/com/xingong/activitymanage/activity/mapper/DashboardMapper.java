package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.vo.dashboard.HeatmapItemVO;
import com.xingong.activitymanage.activity.vo.dashboard.HotActivityVO;
import com.xingong.activitymanage.activity.vo.dashboard.InterestTagVO;
import com.xingong.activitymanage.activity.vo.dashboard.NameValueVO;
import com.xingong.activitymanage.activity.vo.dashboard.StudentRankVO;
import com.xingong.activitymanage.activity.vo.dashboard.TrendItemVO;
import com.xingong.activitymanage.activity.vo.dashboard.TypeMetricVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 首页统计 Mapper。
 *
 * <p>仅统计当前工作组织内本人负责的活动及本人未绑定组织的历史活动
 * （ACTIVITY_OWNER）。时间范围只影响趋势与热力图，不改变累计指标。</p>
 */
@Mapper
public interface DashboardMapper {
    record OwnerScope(Long userId, Long organizationId) {}

    long countActivities(@Param("owner") OwnerScope owner);

    /** 已发布及之后（status 2/3/4/6）的活动数，不含草稿、待审核、已取消 */
    long countPublishedActivities(@Param("owner") OwnerScope owner);

    long countRegistrations(@Param("owner") OwnerScope owner, @Param("status") Integer status);

    /** 当前有效报名：registration.status = 1 且所属活动未被取消（status != 5） */
    long countValidRegistrations(@Param("owner") OwnerScope owner);

    /** 当前有效报名涉及的去重学生人数（同样排除已取消活动） */
    long countDistinctValidStudents(@Param("owner") OwnerScope owner);

    long countCheckedIn(@Param("owner") OwnerScope owner);

    long sumLimitedCapacity(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectStatusDistribution(@Param("owner") OwnerScope owner);

    List<TypeMetricVO> selectTypeDistribution(@Param("owner") OwnerScope owner);

    /** 已发布及之后的活动的类型分布（只统计活动数量） */
    List<NameValueVO> selectPublishedTypeDistribution(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectSkillTagDistribution(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectInterestRegistration(@Param("owner") OwnerScope owner);

    /** 兴趣标签 × 参与：标签持有人数、其中参与人数、有效报名人次 */
    List<InterestTagVO> selectInterestTagAnalysis(@Param("owner") OwnerScope owner);

    /** 学生选择的兴趣标签数量分布（name=标签个数，value=学生人数） */
    List<NameValueVO> selectInterestTagCountDistribution(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectMajorParticipation(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectGradeParticipation(@Param("owner") OwnerScope owner);

    List<NameValueVO> selectClassParticipation(@Param("owner") OwnerScope owner);

    List<StudentRankVO> selectStudentRanking(@Param("owner") OwnerScope owner);

    /** 热门活动：已发布及之后，按当前有效报名数降序，前 10 */
    List<HotActivityVO> selectHotActivitiesByRegistration(@Param("owner") OwnerScope owner);

    /** 热门活动：已发布及之后，按实际签到数降序，前 10 */
    List<HotActivityVO> selectHotActivitiesByCheckIn(@Param("owner") OwnerScope owner);

    List<TrendItemVO> selectActivityTrend(@Param("owner") OwnerScope owner,
                                          @Param("since") LocalDateTime since,
                                          @Param("until") LocalDateTime until);

    List<TrendItemVO> selectRegistrationTrend(@Param("owner") OwnerScope owner,
                                              @Param("since") LocalDateTime since,
                                              @Param("until") LocalDateTime until);

    List<TrendItemVO> selectCheckInTrend(@Param("owner") OwnerScope owner,
                                         @Param("since") LocalDateTime since,
                                         @Param("until") LocalDateTime until);

    List<HeatmapItemVO> selectRegistrationHeatmap(@Param("owner") OwnerScope owner,
                                                   @Param("since") LocalDateTime since);
}

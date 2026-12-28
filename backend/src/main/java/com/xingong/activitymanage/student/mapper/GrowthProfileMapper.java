package com.xingong.activitymanage.student.mapper;

import com.xingong.activitymanage.student.dto.GrowthAggregateDTO;
import com.xingong.activitymanage.student.dto.GrowthTypeCountDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 成长画像实时聚合查询。
 *
 * <p>参与口径统一为：有效报名（registration.status=1）+ 真实签到 + 未取消活动，
 * 参与时间按 attendance.check_time 归属年度。所有时间条件使用半开区间，
 * 避免在索引字段上使用 YEAR()/DATE() 等函数。</p>
 */
@Mapper
public interface GrowthProfileMapper {

    /** 单个学生的年度参与聚合（无记录时返回全 0） */
    GrowthAggregateDTO selectStudentAggregate(@Param("studentId") Long studentId,
                                              @Param("yearStart") LocalDateTime yearStart,
                                              @Param("yearEnd") LocalDateTime yearEnd);

    /** 单个学生按活动类型的年度参与计数 */
    List<GrowthTypeCountDTO> selectStudentTypeCounts(@Param("studentId") Long studentId,
                                                     @Param("yearStart") LocalDateTime yearStart,
                                                     @Param("yearEnd") LocalDateTime yearEnd);

    /** 年度内真实可参与的活动机会，按类型统计（用于区分“0 分”和“无统计机会”） */
    List<GrowthTypeCountDTO> selectOpportunityTypeCounts(@Param("yearStart") LocalDateTime yearStart,
                                                         @Param("yearEnd") LocalDateTime yearEnd);

    /** 同年级有效学生（启用账号，排除当前学生）；年级按 grade_name 跨专业识别 */
    List<Long> selectCohortStudentIds(@Param("gradeName") String gradeName,
                                      @Param("excludeStudentId") Long excludeStudentId);

    /** 年级内多个学生的年度参与聚合，按学生分组 */
    List<GrowthAggregateDTO> selectCohortAggregates(@Param("studentIds") List<Long> studentIds,
                                                    @Param("yearStart") LocalDateTime yearStart,
                                                    @Param("yearEnd") LocalDateTime yearEnd);

    /** 年级内多个学生按活动类型的年度参与计数 */
    List<GrowthTypeCountDTO> selectCohortTypeCounts(@Param("studentIds") List<Long> studentIds,
                                                    @Param("yearStart") LocalDateTime yearStart,
                                                    @Param("yearEnd") LocalDateTime yearEnd);
}

package com.xingong.activitymanage.student.mapper;

import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.student.vo.ActivityConditionRefVO;
import com.xingong.activitymanage.student.vo.ActivityTypeCountVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 个性化推荐候选与评分辅助查询 Mapper。
 *
 * <p>只负责取数与批量取条件，评分规则集中在 RecommendationServiceImpl + RecommendationScore。</p>
 */
@Mapper
public interface RecommendationMapper {

    /** 候选活动：仅已发布(2)/进行中(3)，学生对该状态区间均可读 */
    List<ActivityVO> selectCandidates();

    /** 学生有效报名（status=1）的活动ID，用于排除已报名 */
    List<Long> selectRegisteredActivityIds(@Param("studentId") Long studentId);

    /** 学生历史已完成（activity.status=4）活动的类型分布，用于历史偏好加分 */
    List<ActivityTypeCountVO> selectFinishedTypeDistribution(@Param("studentId") Long studentId);

    /** 候选活动的专业条件集合（activity_id → 专业ID） */
    List<ActivityConditionRefVO> selectMajorConditionRefs(@Param("activityIds") List<Long> activityIds);

    /** 候选活动的年级条件集合 */
    List<ActivityConditionRefVO> selectGradeConditionRefs(@Param("activityIds") List<Long> activityIds);

    /** 候选活动的技能条件集合 */
    List<ActivityConditionRefVO> selectSkillConditionRefs(@Param("activityIds") List<Long> activityIds);

    /**
     * 候选活动的有效兴趣标签集合（activity_id → tag_id）。
     * 只包含 tag_type=1、审核通过且启用的公共兴趣标签，不混入技能条件。
     */
    List<ActivityConditionRefVO> selectInterestTagRefs(@Param("activityIds") List<Long> activityIds);
}

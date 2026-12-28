package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.entity.Evaluation;
import com.xingong.activitymanage.activity.vo.EvaluationRatingCountVO;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动评价 Mapper
 */
@Mapper
public interface EvaluationMapper {

    /** 根据报名记录查询评价（一次报名仅一条评价） */
    Evaluation selectByRegistrationId(Long registrationId);

    int insert(Evaluation evaluation);

    List<EvaluationVO> selectEvaluationList(@Param("activityId") Long activityId,
                                            @Param("offset") int offset,
                                            @Param("pageSize") int pageSize);

    long countEvaluation(Long activityId);

    /** 当前活动有效评价按 1~5 分的数量分布 */
    List<EvaluationRatingCountVO> selectRatingDistribution(@Param("activityId") Long activityId);

    /**
     * AI 反馈分析用：只取有效报名（status=1）对应评价的评分与文字内容，
     * 不查询学生姓名、学号、账号等身份字段。
     */
    List<Evaluation> selectValidEvaluationsForAnalysis(@Param("activityId") Long activityId);

    /** 某个学生提交的全部评价（含活动名称），用于学生综合档案 */
    List<EvaluationVO> selectEvaluationListByStudent(@Param("studentId") Long studentId,
                                                     @Param("offset") int offset,
                                                     @Param("pageSize") int pageSize);

    long countEvaluationByStudent(Long studentId);
}

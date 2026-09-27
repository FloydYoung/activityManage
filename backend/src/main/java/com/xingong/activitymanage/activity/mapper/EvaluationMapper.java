package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.entity.Evaluation;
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
}

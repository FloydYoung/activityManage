package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.vo.EvaluationStatsVO;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 活动评价服务
 */
public interface EvaluationService {

    /** 学生提交评价 */
    void create(Long activityId, EvaluationCreateDTO dto);

    /** 查询本人评价 */
    MyEvaluationVO getMy(Long activityId);

    /** 评价列表分页查询（管理员/负责人） */
    PageResult<EvaluationVO> page(EvaluationQuery query);

    /** 评价统计（管理员/负责人）：评价人数、综合平均分、1~5 分分布 */
    EvaluationStatsVO stats(Long activityId);

    /** 管理员按学生 ID 查询其提交的评价（只读） */
    PageResult<EvaluationVO> pageByStudent(Long studentId, PageQuery query);
}

package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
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
}

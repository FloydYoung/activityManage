package com.xingong.activitymanage.student.service;

import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.student.vo.RecommendationVO;

/**
 * 个性化推荐服务
 */
public interface RecommendationService {

    /** 当前登录学生的推荐活动（按评分降序分页）；身份取自 JWT */
    PageResult<RecommendationVO> recommend(PageQuery query);
}

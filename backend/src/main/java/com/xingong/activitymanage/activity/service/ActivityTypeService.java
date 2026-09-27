package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.ActivityTypeDTO;
import com.xingong.activitymanage.activity.dto.ActivityTypeQuery;
import com.xingong.activitymanage.activity.vo.ActivityTypeVO;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 活动类型服务
 */
public interface ActivityTypeService {

    PageResult<ActivityTypeVO> page(ActivityTypeQuery query);

    ActivityTypeVO getById(Long id);

    Long add(ActivityTypeDTO dto);

    void update(Long id, ActivityTypeDTO dto);

    void delete(Long id);
}

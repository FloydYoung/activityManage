package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 活动服务
 */
public interface ActivityService {

    Long create(ActivityCreateDTO dto);

    void update(Long id, ActivityUpdateDTO dto);

    void delete(Long id);

    PageResult<ActivityVO> page(ActivityQuery query);

    ActivityDetailVO getDetail(Long id);

    ActivityConditionVO getConditions(Long id);

    /** 条件配置页字典选项（专业/年级/班级/技能标签），供非 ADMIN 的负责人使用 */
    ActivityConditionOptionVO getConditionOptions();

    void saveConditions(Long id, ActivityConditionDTO dto);

    void submit(Long id);

    void audit(Long id, ActivityAuditDTO dto);

    void cancel(Long id, ActivityCancelDTO dto);
}

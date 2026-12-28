package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.ActivityTypeQuery;
import com.xingong.activitymanage.activity.entity.ActivityType;
import com.xingong.activitymanage.activity.vo.ActivityTypeVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 活动类型 Mapper
 */
@Mapper
public interface ActivityTypeMapper {

    List<ActivityTypeVO> selectTypeList(ActivityTypeQuery query);

    long countType(ActivityTypeQuery query);

    ActivityType selectById(Long id);

    int insert(ActivityType type);

    int update(ActivityType type);

    int deleteById(Long id);

    /** 查询被引用的业务表名（非空表示有关联，禁止删除） */
    List<String> checkRefs(Long id);

    /** 引用该类型的活动数量 */
    long countActivityRefs(Long id);
}

package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.entity.ActivityResult;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 活动成果照片 Mapper
 */
@Mapper
public interface ActivityResultMapper {

    int insert(ActivityResult activityResult);

    ActivityResult selectById(Long id);

    List<ActivityResultVO> selectListByActivityId(Long activityId);

    int deleteById(Long id);
}

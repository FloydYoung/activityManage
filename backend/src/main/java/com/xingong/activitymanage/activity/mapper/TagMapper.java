package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.vo.TagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 标签 Mapper（只读，用于技能/兴趣标签下拉）
 */
@Mapper
public interface TagMapper {

    /** tagType/status 为空时不过滤 */
    List<TagVO> selectTagList(@Param("tagType") Integer tagType, @Param("status") Integer status);
}

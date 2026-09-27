package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.vo.TagVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 标签 Mapper（只读，用于技能/兴趣标签下拉）
 */
@Mapper
public interface TagMapper {

    /** tagType 为空时查全部 */
    List<TagVO> selectTagList(Integer tagType);
}

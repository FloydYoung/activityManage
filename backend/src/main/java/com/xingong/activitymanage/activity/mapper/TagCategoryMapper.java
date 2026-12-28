package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.entity.TagCategory;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 学生标签一级分类 Mapper。
 */
@Mapper
public interface TagCategoryMapper {

    List<TagCategoryVO> selectCategoryList(@Param("tagType") Integer tagType);

    TagCategoryVO selectCategoryVOById(@Param("id") Long id);

    TagCategory selectById(@Param("id") Long id);

    long countByNameAndType(@Param("categoryName") String categoryName,
                            @Param("tagType") Integer tagType,
                            @Param("excludeId") Long excludeId);

    long countTags(@Param("id") Long id);

    int insert(TagCategory category);

    int update(TagCategory category);

    int deleteById(@Param("id") Long id);

    Long selectFallbackCategoryId(@Param("tagType") Integer tagType);
}

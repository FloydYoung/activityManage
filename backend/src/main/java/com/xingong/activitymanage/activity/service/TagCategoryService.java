package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.TagCategorySaveDTO;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;

import java.util.List;

/**
 * 学生标签一级分类管理（仅 ADMIN）。
 */
public interface TagCategoryService {

    List<TagCategoryVO> list(Integer tagType);

    TagCategoryVO getById(Long id);

    Long add(TagCategorySaveDTO dto);

    void update(Long id, TagCategorySaveDTO dto);

    void delete(Long id);
}

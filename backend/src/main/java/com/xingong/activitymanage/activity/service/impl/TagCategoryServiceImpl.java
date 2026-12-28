package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.TagCategorySaveDTO;
import com.xingong.activitymanage.activity.entity.TagCategory;
import com.xingong.activitymanage.activity.mapper.TagCategoryMapper;
import com.xingong.activitymanage.activity.service.TagCategoryService;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 标签一级分类管理实现。
 */
@Service
public class TagCategoryServiceImpl implements TagCategoryService {

    private final TagCategoryMapper tagCategoryMapper;

    public TagCategoryServiceImpl(TagCategoryMapper tagCategoryMapper) {
        this.tagCategoryMapper = tagCategoryMapper;
    }

    @Override
    public List<TagCategoryVO> list(Integer tagType) {
        validateTagTypeNullable(tagType);
        return tagCategoryMapper.selectCategoryList(tagType);
    }

    @Override
    public TagCategoryVO getById(Long id) {
        TagCategoryVO vo = id == null ? null : tagCategoryMapper.selectCategoryVOById(id);
        if (vo == null) {
            throw new BusinessException("标签分类不存在");
        }
        return vo;
    }

    @Override
    public Long add(TagCategorySaveDTO dto) {
        String name = normalizeName(dto.getCategoryName());
        validateTagType(dto.getTagType());
        if (tagCategoryMapper.countByNameAndType(name, dto.getTagType(), null) > 0) {
            throw new BusinessException("同类型下已存在同名分类");
        }
        TagCategory category = new TagCategory();
        category.setCategoryName(name);
        category.setTagType(dto.getTagType());
        category.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        tagCategoryMapper.insert(category);
        return category.getId();
    }

    @Override
    public void update(Long id, TagCategorySaveDTO dto) {
        TagCategory existing = requireCategory(id);
        String name = normalizeName(dto.getCategoryName());
        validateTagType(dto.getTagType());
        if (!dto.getTagType().equals(existing.getTagType())
                && tagCategoryMapper.countTags(id) > 0) {
            throw new BusinessException("该分类下已有标签，不能修改分类类型");
        }
        if (tagCategoryMapper.countByNameAndType(name, dto.getTagType(), id) > 0) {
            throw new BusinessException("同类型下已存在同名分类");
        }
        TagCategory category = new TagCategory();
        category.setId(id);
        category.setCategoryName(name);
        category.setTagType(dto.getTagType());
        category.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        tagCategoryMapper.update(category);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireCategory(id);
        if (tagCategoryMapper.countTags(id) > 0) {
            throw new BusinessException("该分类下仍有标签，不能删除");
        }
        tagCategoryMapper.deleteById(id);
    }

    private TagCategory requireCategory(Long id) {
        TagCategory category = id == null ? null : tagCategoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException("标签分类不存在");
        }
        return category;
    }

    private void validateTagTypeNullable(Integer tagType) {
        if (tagType != null) {
            validateTagType(tagType);
        }
    }

    private void validateTagType(Integer tagType) {
        if (tagType == null || (tagType != TagType.INTEREST && tagType != TagType.SKILL)) {
            throw new BusinessException("标签分类类型不合法");
        }
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException("分类名称不能为空");
        }
        if (trimmed.length() > 100) {
            throw new BusinessException("分类名称不能超过100个字符");
        }
        return trimmed;
    }
}

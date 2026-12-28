package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.TagAdminQuery;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.entity.Tag;
import com.xingong.activitymanage.activity.entity.TagCategory;
import com.xingong.activitymanage.activity.mapper.TagAdminMapper;
import com.xingong.activitymanage.activity.mapper.TagCategoryMapper;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 标签管理服务实现。
 *
 * <p>删除采用物理删除，但只允许删除「无任何引用」的标签；
 * 已有学生/活动条件引用的标签只能停用，以保证历史数据完整。</p>
 */
@Service
public class TagAdminServiceImpl implements TagAdminService {

    private final TagAdminMapper tagAdminMapper;
    private final TagCategoryMapper tagCategoryMapper;

    public TagAdminServiceImpl(TagAdminMapper tagAdminMapper, TagCategoryMapper tagCategoryMapper) {
        this.tagAdminMapper = tagAdminMapper;
        this.tagCategoryMapper = tagCategoryMapper;
    }

    @Override
    public PageResult<TagAdminVO> page(TagAdminQuery query) {
        List<TagAdminVO> list = tagAdminMapper.selectTagPage(query);
        long total = tagAdminMapper.countTag(query);
        return PageResult.of(list, total);
    }

    @Override
    public TagAdminVO getById(Long id) {
        Tag tag = requireTag(id);
        return toVO(tag);
    }

    @Override
    public Long add(TagSaveDTO dto) {
        validateTagType(dto.getTagType());
        String name = normalizeName(dto.getTagName());
        if (tagAdminMapper.countByNameAndType(name, dto.getTagType(), null) > 0) {
            throw new BusinessException("同类型下已存在同名标签");
        }
        Tag tag = new Tag();
        tag.setTagName(name);
        tag.setTagType(dto.getTagType());
        tag.setCategoryId(resolveCategoryId(dto.getCategoryId(), dto.getTagType()));
        tag.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        tag.setStatus(normalizeStatus(dto.getStatus()));
        // 管理员新增的标签直接生效，不进入学生自定义标签审核队列
        tag.setReviewStatus(1);
        tag.setDescription(trimToNull(dto.getDescription()));
        tagAdminMapper.insert(tag);
        return tag.getId();
    }

    @Override
    public void update(Long id, TagSaveDTO dto) {
        Tag existing = requireTag(id);
        validateTagType(dto.getTagType());
        long studentRefs = tagAdminMapper.countStudentRefs(id);
        long activityRefs = tagAdminMapper.countActivityRefs(id);
        long activityInterestRefs = tagAdminMapper.countActivityInterestRefs(id);
        if (!dto.getTagType().equals(existing.getTagType())
                && (studentRefs > 0 || activityRefs > 0 || activityInterestRefs > 0)) {
            throw new BusinessException("该标签已被引用，不能修改标签类型");
        }
        String name = normalizeName(dto.getTagName());
        if (tagAdminMapper.countByNameAndType(name, dto.getTagType(), id) > 0) {
            throw new BusinessException("同类型下已存在同名标签");
        }
        Long categoryId = dto.getCategoryId() != null
                ? resolveCategoryId(dto.getCategoryId(), dto.getTagType())
                : resolveCategoryId(existing.getCategoryId(), dto.getTagType());
        Tag tag = new Tag();
        tag.setId(id);
        tag.setTagName(name);
        tag.setTagType(dto.getTagType());
        tag.setCategoryId(categoryId);
        tag.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        tag.setStatus(dto.getStatus() == null ? existing.getStatus() : normalizeStatus(dto.getStatus()));
        tag.setDescription(dto.getDescription() == null
                ? existing.getDescription() : trimToNull(dto.getDescription()));
        tagAdminMapper.update(tag);
    }

    @Override
    public void review(Long id, Integer reviewStatus) {
        Tag existing = requireTag(id);
        if (reviewStatus == null || (reviewStatus != 1 && reviewStatus != 2)) {
            throw new BusinessException("审核结果不合法");
        }
        if (existing.getCreatedBy() == null) {
            throw new BusinessException("仅学生提交的自定义标签需要审核");
        }
        if (existing.getReviewStatus() != null && existing.getReviewStatus() == reviewStatus) {
            return;
        }
        // 审核通过后才对全体学生可见；驳回保持停用，已有学生关联不会被删除
        tagAdminMapper.updateReviewStatus(id, reviewStatus, reviewStatus == 1 ? 1 : 0);
    }

    @Override
    public void delete(Long id) {
        requireTag(id);
        long studentRefs = tagAdminMapper.countStudentRefs(id);
        long activityRefs = tagAdminMapper.countActivityRefs(id);
        long activityInterestRefs = tagAdminMapper.countActivityInterestRefs(id);
        if (studentRefs > 0 || activityRefs > 0 || activityInterestRefs > 0) {
            throw new BusinessException("该标签已被学生、活动条件或活动兴趣引用，请停用而非删除");
        }
        tagAdminMapper.deleteById(id);
    }

    // ---------- 内部 ----------

    private Tag requireTag(Long id) {
        Tag tag = id == null ? null : tagAdminMapper.selectById(id);
        if (tag == null) {
            throw new BusinessException("标签不存在");
        }
        return tag;
    }

    private void validateTagType(Integer tagType) {
        if (tagType == null || (tagType != TagType.INTEREST && tagType != TagType.SKILL)) {
            throw new BusinessException("标签类型不合法");
        }
    }

    private int normalizeStatus(Integer status) {
        if (status == null) {
            return 1;
        }
        if (status != 0 && status != 1) {
            throw new BusinessException("标签状态不合法");
        }
        return status;
    }

    /**
     * 校验分类属于同一标签类型；未指定时使用“其他兴趣/其他技能”兜底分类。
     */
    private Long resolveCategoryId(Long categoryId, Integer tagType) {
        if (categoryId == null) {
            Long fallback = tagCategoryMapper.selectFallbackCategoryId(tagType);
            if (fallback == null) {
                throw new BusinessException("未配置该类型的兜底标签分类");
            }
            return fallback;
        }
        TagCategory category = tagCategoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException("标签分类不存在");
        }
        if (!tagType.equals(category.getTagType())) {
            throw new BusinessException("标签分类与标签类型不一致");
        }
        return categoryId;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException("标签名称不能为空");
        }
        if (trimmed.length() > 50) {
            throw new BusinessException("标签名称不能超过50个字符");
        }
        return trimmed;
    }

    private TagAdminVO toVO(Tag tag) {
        TagAdminVO vo = new TagAdminVO();
        vo.setId(tag.getId());
        vo.setTagName(tag.getTagName());
        vo.setTagType(tag.getTagType());
        vo.setCategoryId(tag.getCategoryId());
        if (tag.getCategoryId() != null) {
            TagCategory category = tagCategoryMapper.selectById(tag.getCategoryId());
            if (category != null) {
                vo.setCategoryName(category.getCategoryName());
                vo.setCategorySortOrder(category.getSortOrder());
            }
        }
        vo.setSortOrder(tag.getSortOrder());
        vo.setStatus(tag.getStatus());
        vo.setReviewStatus(tag.getReviewStatus());
        vo.setCreatedBy(tag.getCreatedBy());
        vo.setDescription(tag.getDescription());
        vo.setCreateTime(tag.getCreateTime());
        vo.setStudentRefCount(tagAdminMapper.countStudentRefs(tag.getId()));
        vo.setActivityRefCount(tagAdminMapper.countActivityRefs(tag.getId()));
        vo.setActivityInterestRefCount(tagAdminMapper.countActivityInterestRefs(tag.getId()));
        return vo;
    }
}

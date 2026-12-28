package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.TagCategorySaveDTO;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.service.TagCategoryService;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 标签一级分类与分类下标签的集成测试。
 */
@SpringBootTest
class TagCategoryTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private TagCategoryService tagCategoryService;

    @Autowired
    private TagAdminService tagAdminService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long tagId : tagIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM activity_skill_condition WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tagId);
        }
        for (Long categoryId : categoryIds) {
            jdbcTemplate.update("DELETE FROM tag_category WHERE id=?", categoryId);
        }
        tagIds.clear();
        categoryIds.clear();
    }

    private long createCategory(String name, int tagType) {
        TagCategorySaveDTO dto = new TagCategorySaveDTO();
        dto.setCategoryName(name + SEQ.incrementAndGet());
        dto.setTagType(tagType);
        dto.setSortOrder(0);
        Long id = tagCategoryService.add(dto);
        categoryIds.add(id);
        return id;
    }

    private long createTag(String name, int tagType, Long categoryId) {
        TagSaveDTO dto = new TagSaveDTO();
        dto.setTagName(name + SEQ.incrementAndGet());
        dto.setTagType(tagType);
        dto.setCategoryId(categoryId);
        dto.setSortOrder(0);
        dto.setStatus(1);
        Long id = tagAdminService.add(dto);
        tagIds.add(id);
        return id;
    }

    @Test
    void 分类新增_同类型同名拒绝_跨类型同名允许() {
        String base = "分类测试" + SEQ.incrementAndGet();
        TagCategorySaveDTO first = new TagCategorySaveDTO();
        first.setCategoryName(base);
        first.setTagType(TagType.INTEREST);
        Long interestId = tagCategoryService.add(first);
        categoryIds.add(interestId);

        TagCategorySaveDTO duplicate = new TagCategorySaveDTO();
        duplicate.setCategoryName(base);
        duplicate.setTagType(TagType.INTEREST);
        BusinessException ex = assertThrows(BusinessException.class, () -> tagCategoryService.add(duplicate));
        assertTrue(ex.getMessage().contains("同名"));

        TagCategorySaveDTO skill = new TagCategorySaveDTO();
        skill.setCategoryName(base);
        skill.setTagType(TagType.SKILL);
        Long skillId = tagCategoryService.add(skill);
        categoryIds.add(skillId);
        assertNotNull(tagCategoryService.getById(skillId));
        assertEquals(0L, tagCategoryService.getById(skillId).getTagCount());
    }

    @Test
    void 分类与标签类型一致_分类回显与引用保护() {
        long categoryId = createCategory("兴趣分类", TagType.INTEREST);
        long tagId = createTag("分类标签", TagType.INTEREST, categoryId);

        TagAdminVO tag = tagAdminService.getById(tagId);
        assertEquals(categoryId, tag.getCategoryId());
        assertEquals(tagCategoryService.getById(categoryId).getCategoryName(), tag.getCategoryName());

        TagSaveDTO wrongCategory = new TagSaveDTO();
        wrongCategory.setTagName("类型不一致" + SEQ.incrementAndGet());
        wrongCategory.setTagType(TagType.SKILL);
        wrongCategory.setCategoryId(categoryId);
        assertThrows(BusinessException.class, () -> tagAdminService.add(wrongCategory));

        assertThrows(BusinessException.class, () -> tagCategoryService.delete(categoryId));

        TagCategorySaveDTO update = new TagCategorySaveDTO();
        update.setCategoryName("兴趣分类改名" + SEQ.incrementAndGet());
        update.setTagType(TagType.SKILL);
        update.setSortOrder(0);
        assertThrows(BusinessException.class, () -> tagCategoryService.update(categoryId, update));
    }

    @Test
    void 无分类标签落兜底分类_空分类可删除() {
        TagSaveDTO dto = new TagSaveDTO();
        dto.setTagName("兜底分类标签" + SEQ.incrementAndGet());
        dto.setTagType(TagType.SKILL);
        dto.setStatus(1);
        Long tagId = tagAdminService.add(dto);
        tagIds.add(tagId);

        TagAdminVO tag = tagAdminService.getById(tagId);
        assertNotNull(tag.getCategoryId());
        assertEquals("其他技能", tag.getCategoryName());

        long emptyCategory = createCategory("空分类", TagType.SKILL);
        tagCategoryService.delete(emptyCategory);
        categoryIds.remove(emptyCategory);
        assertThrows(BusinessException.class, () -> tagCategoryService.getById(emptyCategory));
    }
}

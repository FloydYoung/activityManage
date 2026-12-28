package com.xingong.activitymanage.ai.service;

import com.xingong.activitymanage.ai.dto.ActivityInterestTagRequest;
import com.xingong.activitymanage.ai.vo.ActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiCustomInterestTagSuggestionVO;
import com.xingong.activitymanage.ai.vo.AiInterestTagSuggestionVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 活动兴趣标签建议的数据库校验：只接受公共有效兴趣标签，AI 结果不写库。
 */
@SpringBootTest
class ActivityInterestTagServiceTest {

    @Autowired
    private ActivityInterestTagService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private AiServiceClient aiServiceClient;

    private ActivityInterestTagRequest request() {
        ActivityInterestTagRequest request = new ActivityInterestTagRequest();
        request.setActivityName("校园编程马拉松");
        request.setKeywords("编程、人工智能、团队协作");
        request.setGoal("提升编程实践能力");
        request.setDescription("组队完成编程挑战");
        request.setActivityType("科技竞赛");
        return request;
    }

    private AiInterestTagSuggestionVO existing(long id, String name, double confidence) {
        AiInterestTagSuggestionVO vo = new AiInterestTagSuggestionVO();
        vo.setTagId(id);
        vo.setTagName(name);
        vo.setReason("与活动主题相关");
        vo.setConfidence(confidence);
        return vo;
    }

    private AiCustomInterestTagSuggestionVO custom(String name, String category, double confidence) {
        AiCustomInterestTagSuggestionVO vo = new AiCustomInterestTagSuggestionVO();
        vo.setTagName(name);
        vo.setCategoryName(category);
        vo.setReason("现有标签无法完全表达");
        vo.setConfidence(confidence);
        return vo;
    }

    @Test
    void 只保留数据库公共有效兴趣标签并过滤非法结果() {
        List<Map<String, Object>> interests = jdbcTemplate.queryForList(
                "SELECT id, tag_name, category_id FROM tag "
                        + "WHERE tag_type=1 AND status=1 AND review_status=1 AND category_id IS NOT NULL "
                        + "ORDER BY id LIMIT 2");
        assertTrue(interests.size() >= 2, "测试库至少需要两个公共兴趣标签");
        long firstId = ((Number) interests.get(0).get("id")).longValue();
        String firstName = String.valueOf(interests.get(0).get("tag_name"));
        long secondId = ((Number) interests.get(1).get("id")).longValue();
        String secondName = String.valueOf(interests.get(1).get("tag_name"));

        Map<String, Object> skill = jdbcTemplate.queryForMap(
                "SELECT id, tag_name FROM tag WHERE tag_type=2 AND status=1 AND review_status=1 LIMIT 1");
        long skillId = ((Number) skill.get("id")).longValue();
        String skillName = String.valueOf(skill.get("tag_name"));

        String categoryName = jdbcTemplate.queryForObject(
                "SELECT category_name FROM tag_category WHERE tag_type=1 AND category_name<>'其他兴趣' LIMIT 1",
                String.class);
        long beforeTag = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tag", Long.class);
        long beforeStudentTag = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_tag", Long.class);
        long beforeActivityTag = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM activity_interest_tag", Long.class);

        String suffix = String.valueOf(System.currentTimeMillis() % 1_000_000);
        String customName = "P19算法竞赛" + suffix;
        String fallbackName = "P19校园创客" + suffix;

        AiActivityInterestTagResultVO ai = new AiActivityInterestTagResultVO();
        ai.setDurationMs(66);
        ai.setInterestTags(List.of(
                existing(firstId, firstName, 0.95D),          // 正常
                existing(firstId, firstName, 0.8D),            // 重复
                existing(secondId, "名称被模型改错", 0.9D),      // ID 与名称不匹配
                existing(skillId, skillName, 0.9D),            // 技能标签不在候选中
                existing(secondId, secondName, 0.2D)           // 置信度过低
        ));
        ai.setCustomTagSuggestions(List.of(
                custom(customName, categoryName, 0.8D),          // 正常自定义建议
                custom(firstName, categoryName, 0.8D),           // 与已有标签同名
                custom(fallbackName, "不存在的分类", 0.7D),       // 分类不存在 -> 兜底
                custom("P19低置信度" + suffix, categoryName, 0.1D) // 置信度过低
        ));
        when(aiServiceClient.generateActivityInterestTags(any())).thenReturn(ai);

        ActivityInterestTagResultVO result = service.generate(request());

        assertTrue(result.isAiAvailable());
        assertEquals(1, result.getInterestTags().size());
        assertEquals(firstId, result.getInterestTags().get(0).getId());
        assertTrue(result.getInterestTags().get(0).isExistingTag());
        assertEquals(2, result.getCustomTagSuggestions().size());
        assertEquals(customName, result.getCustomTagSuggestions().get(0).getTagName());
        assertEquals(fallbackName, result.getCustomTagSuggestions().get(1).getTagName());
        assertEquals("其他兴趣", result.getCustomTagSuggestions().get(1).getCategoryName());
        assertFalse(result.getCustomTagSuggestions().get(0).isExistingTag());

        assertEquals(beforeTag, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tag", Long.class),
                "AI 建议不得创建公共标签");
        assertEquals(beforeStudentTag, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_tag", Long.class),
                "AI 建议不得修改学生个人标签");
        assertEquals(beforeActivityTag, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM activity_interest_tag", Long.class),
                "AI 建议不得自动写入活动标签关联");
    }

    @Test
    void AI异常时降级为手动选择() {
        when(aiServiceClient.generateActivityInterestTags(any()))
                .thenThrow(new BusinessException("AI 服务响应超时，请稍后重试"));

        ActivityInterestTagResultVO result = service.generate(request());

        assertFalse(result.isAiAvailable());
        assertTrue(result.getInterestTags().isEmpty());
        assertTrue(result.getCustomTagSuggestions().isEmpty());
        assertTrue(result.getMessage().contains("手动选择"));
    }
}

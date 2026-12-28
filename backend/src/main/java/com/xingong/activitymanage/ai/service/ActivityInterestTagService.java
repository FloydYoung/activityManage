package com.xingong.activitymanage.ai.service;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.mapper.TagCategoryMapper;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.ai.dto.AiActivityInterestTagRequest;
import com.xingong.activitymanage.ai.dto.AiInterestCategoryOption;
import com.xingong.activitymanage.ai.dto.AiInterestTagCandidate;
import com.xingong.activitymanage.ai.dto.ActivityInterestTagRequest;
import com.xingong.activitymanage.ai.vo.ActivityCustomInterestTagVO;
import com.xingong.activitymanage.ai.vo.ActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.ActivityInterestTagVO;
import com.xingong.activitymanage.ai.vo.AiActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiCustomInterestTagSuggestionVO;
import com.xingong.activitymanage.ai.vo.AiInterestTagSuggestionVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 活动兴趣标签建议服务：AI 只做候选选择，后端按数据库重新校验。
 *
 * <p>只读取公共有效兴趣标签（tag_type=1、status=1、review_status=1），
 * 不创建标签、不写活动关联、不修改学生个人标签或活动技能条件。</p>
 */
@Service
public class ActivityInterestTagService {

    private static final Logger log = LoggerFactory.getLogger(ActivityInterestTagService.class);
    private static final int MAX_EXISTING = 8;
    private static final int MAX_CUSTOM = 3;
    private static final double MIN_CONFIDENCE = 0.5D;
    private static final int REASON_MAX_LENGTH = 200;
    private static final String FALLBACK_CATEGORY = "其他兴趣";

    private final AiServiceClient aiServiceClient;
    private final TagService tagService;
    private final TagCategoryMapper tagCategoryMapper;

    public ActivityInterestTagService(AiServiceClient aiServiceClient,
                                      TagService tagService,
                                      TagCategoryMapper tagCategoryMapper) {
        this.aiServiceClient = aiServiceClient;
        this.tagService = tagService;
        this.tagCategoryMapper = tagCategoryMapper;
    }

    public ActivityInterestTagResultVO generate(ActivityInterestTagRequest request) {
        List<TagVO> publicTags = tagService.list(TagType.INTEREST);
        List<TagCategoryVO> categories = tagCategoryMapper.selectCategoryList(TagType.INTEREST);
        if (publicTags == null || publicTags.isEmpty()) {
            return unavailable("暂无可用公共兴趣标签，请先维护标签库或手动选择");
        }
        if (categories == null) {
            categories = new ArrayList<>();
        }

        Map<Long, TagVO> tagById = new HashMap<>();
        Map<String, TagVO> tagByName = new HashMap<>();
        List<AiInterestTagCandidate> candidates = new ArrayList<>();
        for (TagVO tag : publicTags) {
            tagById.put(tag.getId(), tag);
            tagByName.put(normalize(tag.getTagName()), tag);
            candidates.add(new AiInterestTagCandidate(tag.getId(), tag.getTagName(),
                    tag.getCategoryId(), tag.getCategoryName()));
        }
        List<AiInterestCategoryOption> categoryOptions = new ArrayList<>();
        Map<String, String> categoryNameByNormalized = new HashMap<>();
        for (TagCategoryVO category : categories) {
            categoryOptions.add(new AiInterestCategoryOption(category.getId(), category.getCategoryName()));
            categoryNameByNormalized.put(normalize(category.getCategoryName()), category.getCategoryName());
        }

        AiActivityInterestTagRequest aiRequest = new AiActivityInterestTagRequest();
        aiRequest.setActivityName(request.getActivityName());
        aiRequest.setKeywords(request.getKeywords());
        aiRequest.setGoal(request.getGoal());
        aiRequest.setDescription(request.getDescription());
        aiRequest.setActivityType(request.getActivityType());
        aiRequest.setCategories(categoryOptions);
        aiRequest.setTags(candidates);

        AiActivityInterestTagResultVO aiResult;
        try {
            aiResult = aiServiceClient.generateActivityInterestTags(aiRequest);
        } catch (BusinessException e) {
            log.warn("活动兴趣标签 AI 调用失败，降级为手动选择: {}", e.getMessage());
            return unavailable("AI 标签建议暂时不可用，请手动选择兴趣标签");
        }

        ActivityInterestTagResultVO result = new ActivityInterestTagResultVO();
        result.setAiAvailable(true);
        result.setDurationMs(aiResult.getDurationMs());

        List<AiInterestTagSuggestionVO> aiTags = aiResult.getInterestTags() == null
                ? java.util.Collections.emptyList() : aiResult.getInterestTags();
        List<AiCustomInterestTagSuggestionVO> aiCustomTags = aiResult.getCustomTagSuggestions() == null
                ? java.util.Collections.emptyList() : aiResult.getCustomTagSuggestions();

        Set<Long> selectedIds = new LinkedHashSet<>();
        Set<String> selectedNames = new LinkedHashSet<>();
        for (AiInterestTagSuggestionVO item : aiTags) {
            if (result.getInterestTags().size() >= MAX_EXISTING) {
                break;
            }
            TagVO tag = resolveExisting(item, tagById, tagByName);
            if (tag == null || selectedIds.contains(tag.getId())
                    || item.getConfidence() == null || item.getConfidence() < MIN_CONFIDENCE) {
                continue;
            }
            ActivityInterestTagVO vo = new ActivityInterestTagVO();
            vo.setId(tag.getId());
            vo.setTagName(tag.getTagName());
            vo.setCategoryId(tag.getCategoryId());
            vo.setCategoryName(tag.getCategoryName());
            vo.setReason(truncate(item.getReason()));
            vo.setConfidence(item.getConfidence());
            vo.setExistingTag(true);
            result.getInterestTags().add(vo);
            selectedIds.add(tag.getId());
            selectedNames.add(normalize(tag.getTagName()));
        }

        Set<String> customNames = new LinkedHashSet<>();
        for (AiCustomInterestTagSuggestionVO item : aiCustomTags) {
            if (result.getCustomTagSuggestions().size() >= MAX_CUSTOM) {
                break;
            }
            String name = item.getTagName() == null ? "" : item.getTagName().trim();
            String normalized = normalize(name);
            if (normalized.isEmpty() || name.length() > 50
                    || item.getConfidence() == null || item.getConfidence() < MIN_CONFIDENCE
                    || selectedNames.contains(normalized)
                    || customNames.contains(normalized)
                    || tagByName.containsKey(normalized)) {
                continue;
            }
            ActivityCustomInterestTagVO vo = new ActivityCustomInterestTagVO();
            vo.setTagName(name);
            vo.setCategoryName(resolveCustomCategory(item.getCategoryName(), categoryNameByNormalized));
            vo.setReason(truncate(item.getReason()));
            vo.setConfidence(item.getConfidence());
            vo.setExistingTag(false);
            result.getCustomTagSuggestions().add(vo);
            customNames.add(normalized);
        }

        if (result.getInterestTags().isEmpty() && result.getCustomTagSuggestions().isEmpty()) {
            result.setMessage("AI 未给出足够相关的兴趣标签，请手动选择");
        }
        return result;
    }

    private TagVO resolveExisting(AiInterestTagSuggestionVO item,
                                  Map<Long, TagVO> tagById,
                                  Map<String, TagVO> tagByName) {
        if (item.getTagId() != null) {
            TagVO byId = tagById.get(item.getTagId());
            if (byId == null) {
                // 提供了ID却不在公共兴趣标签候选中：可能指向技能标签或已停用标签，拒绝
                return null;
            }
            // ID 与名称必须同时匹配，避免模型错配标签ID
            return normalize(byId.getTagName()).equals(normalize(item.getTagName())) ? byId : null;
        }
        return tagByName.get(normalize(item.getTagName()));
    }

    private String resolveCustomCategory(String categoryName,
                                         Map<String, String> knownCategories) {
        if (categoryName != null) {
            String known = knownCategories.get(normalize(categoryName));
            if (known != null) {
                return known;
            }
        }
        String fallback = knownCategories.get(normalize(FALLBACK_CATEGORY));
        return fallback == null ? FALLBACK_CATEGORY : fallback;
    }

    private ActivityInterestTagResultVO unavailable(String message) {
        ActivityInterestTagResultVO result = new ActivityInterestTagResultVO();
        result.setAiAvailable(false);
        result.setMessage(message);
        return result;
    }

    private String normalize(String value) {
        String text = value == null ? "" : value.trim();
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    private String truncate(String value) {
        String text = value == null ? "" : value.trim();
        return text.length() <= REASON_MAX_LENGTH ? text : text.substring(0, REASON_MAX_LENGTH);
    }
}

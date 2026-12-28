package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.CustomTagClassifyDTO;
import com.xingong.activitymanage.activity.dto.CustomTagSaveDTO;
import com.xingong.activitymanage.activity.entity.Tag;
import com.xingong.activitymanage.activity.entity.TagCategory;
import com.xingong.activitymanage.activity.mapper.TagAdminMapper;
import com.xingong.activitymanage.activity.mapper.TagCategoryMapper;
import com.xingong.activitymanage.activity.service.CustomTagService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.service.TagClassifyRateLimiter;
import com.xingong.activitymanage.activity.vo.CustomTagClassifyVO;
import com.xingong.activitymanage.activity.vo.CustomTagSaveVO;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.ai.dto.AiTagClassifyCategory;
import com.xingong.activitymanage.ai.service.AiServiceClient;
import com.xingong.activitymanage.ai.vo.AiTagClassifyResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.student.mapper.StudentTagMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 学生自定义标签服务实现。
 *
 * <p>核心约束：
 * <ul>
 *   <li>兴趣与技能完全隔离：查重、候选分类、关联全部按 tag_type 处理；</li>
 *   <li>完全同名只复用，不新建；相似标签只提示，必须学生确认，绝不自动合并；</li>
 *   <li>新建标签 status=0、review_status=0，仅创建者本人可关联，管理员审核通过后才进入公共字典；</li>
 *   <li>AI 返回值一律用数据库分类/标签重新校验，AI 失败不影响手动选择分类。</li>
 * </ul>
 */
@Service
public class CustomTagServiceImpl implements CustomTagService {

    private static final Logger log = LoggerFactory.getLogger(CustomTagServiceImpl.class);

    private static final int REVIEW_PENDING = 0;
    private static final int REVIEW_APPROVED = 1;
    private static final int REVIEW_REJECTED = 2;
    private static final double SIMILARITY_THRESHOLD = 0.7D;
    private static final int REASON_MAX_LENGTH = 200;

    private static final String RESULT_CREATED_PENDING = "CREATED_PENDING";
    private static final String RESULT_REUSED_EXISTING = "REUSED_EXISTING";
    private static final String RESULT_ALREADY_PENDING = "ALREADY_PENDING";
    private static final String RESULT_CONFIRM_REQUIRED = "CONFIRM_REQUIRED";

    private final TagAdminMapper tagAdminMapper;
    private final TagCategoryMapper tagCategoryMapper;
    private final StudentTagMapper studentTagMapper;
    private final RegistrationService registrationService;
    private final AiServiceClient aiServiceClient;
    private final TagClassifyRateLimiter rateLimiter;

    public CustomTagServiceImpl(TagAdminMapper tagAdminMapper,
                                TagCategoryMapper tagCategoryMapper,
                                StudentTagMapper studentTagMapper,
                                RegistrationService registrationService,
                                AiServiceClient aiServiceClient,
                                TagClassifyRateLimiter rateLimiter) {
        this.tagAdminMapper = tagAdminMapper;
        this.tagCategoryMapper = tagCategoryMapper;
        this.studentTagMapper = studentTagMapper;
        this.registrationService = registrationService;
        this.aiServiceClient = aiServiceClient;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public CustomTagClassifyVO classify(CustomTagClassifyDTO dto) {
        String name = normalizeAndValidateName(dto == null ? null : dto.getTagName());
        int requestedType = validateTagType(dto.getTagType());
        String description = trimToNull(dto.getDescription());

        Long userId = SecurityUtils.getUserId();
        rateLimiter.check(userId);

        List<TagCategoryVO> categories = emptyIfNull(tagCategoryMapper.selectCategoryList(null));
        Map<Long, TagCategoryVO> categoryById = new HashMap<>();
        List<AiTagClassifyCategory> aiCategories = new ArrayList<>();
        for (TagCategoryVO category : categories) {
            categoryById.put(category.getId(), category);
            aiCategories.add(new AiTagClassifyCategory(
                    category.getId(), category.getCategoryName(), category.getTagType()));
        }

        CustomTagClassifyVO vo;
        try {
            AiTagClassifyResultVO ai = aiServiceClient.classifyTag(
                    name, requestedType, description, aiCategories);
            vo = buildAiResult(name, requestedType, ai, categoryById);
        } catch (BusinessException e) {
            log.warn("标签分类 AI 调用失败，使用本地兜底分类: {}", e.getMessage());
            vo = buildFallback(name, requestedType);
        }
        // 完全同名且已公开的标签优先作为“可直接复用”建议
        Tag exact = findExactApproved(name, vo.getTagType());
        if (exact != null) {
            vo.setSuggestedExistingTagId(exact.getId());
            vo.setSuggestedExistingTagName(exact.getTagName());
        }
        return vo;
    }

    @Override
    @Transactional
    public CustomTagSaveVO save(CustomTagSaveDTO dto) {
        String name = normalizeAndValidateName(dto == null ? null : dto.getTagName());
        int tagType = validateTagType(dto.getTagType());
        TagCategory category = requireCategory(dto.getCategoryId(), tagType);
        String description = trimToNull(dto.getDescription());

        StudentVO student = registrationService.getCurrentStudent();
        Long studentId = student.getId();
        Long userId = SecurityUtils.getUserId();

        // 1) 同类型完全同名：复用已有标签，绝不新建
        Tag exact = findExact(name, tagType);
        if (exact != null) {
            return reuseExact(exact, studentId, userId);
        }

        // 2) 近似标签：只提示，等待学生确认；不自动合并
        Tag similar = findSimilar(name, tagType);
        if (similar != null && !Boolean.TRUE.equals(dto.getConfirmSimilar())) {
            CustomTagSaveVO vo = baseSaveResult(RESULT_CONFIRM_REQUIRED, name, tagType, category);
            vo.setSimilarTagId(similar.getId());
            vo.setSimilarTagName(similar.getTagName());
            vo.setMessage("已存在相似标签「" + similar.getTagName() + "」，请确认是否仍要创建新标签");
            return vo;
        }

        // 3) 新建待审核标签并只关联当前学生
        Tag tag = new Tag();
        tag.setTagName(name);
        tag.setTagType(tagType);
        tag.setCategoryId(category.getId());
        tag.setCreatedBy(userId);
        tag.setSortOrder(0);
        tag.setStatus(0);
        tag.setReviewStatus(REVIEW_PENDING);
        tag.setDescription(description);
        tagAdminMapper.insert(tag);

        studentTagMapper.insertAssociationIgnore(studentId, tag.getId());

        CustomTagSaveVO vo = baseSaveResult(RESULT_CREATED_PENDING, name, tagType, category);
        vo.setTagId(tag.getId());
        vo.setPending(true);
        vo.setAssociated(true);
        vo.setMessage("标签已提交审核，审核通过后将出现在公共标签库");
        return vo;
    }

    // ---------- AI 结果 ----------

    private CustomTagClassifyVO buildAiResult(String name, int requestedType,
                                              AiTagClassifyResultVO ai,
                                              Map<Long, TagCategoryVO> categoryById) {
        Integer aiType = ai.getTagType();
        TagCategoryVO category = categoryById.get(ai.getCategoryId());
        // 模型类型/分类必须落在数据库真实数据上，否则整体降级为手动选择
        if (aiType == null || (aiType != TagType.INTEREST && aiType != TagType.SKILL)
                || category == null || !aiType.equals(category.getTagType())) {
            log.warn("AI 标签分类结果未通过数据库校验 categoryId={} tagType={}",
                    ai.getCategoryId(), aiType);
            return buildFallback(name, requestedType);
        }

        CustomTagClassifyVO vo = new CustomTagClassifyVO();
        vo.setTagName(name);
        vo.setRequestedTagType(requestedType);
        vo.setTagType(aiType);
        vo.setTypeMismatch(aiType != requestedType);
        vo.setCategoryId(category.getId());
        vo.setCategoryName(category.getCategoryName());
        vo.setConfidence(ai.getConfidence() == null ? 0D : ai.getConfidence());
        vo.setReason(truncate(ai.getReason(), REASON_MAX_LENGTH));
        vo.setAiAvailable(true);

        Long suggestedId = ai.getSuggestedExistingTagId();
        if (suggestedId != null) {
            Tag suggested = tagAdminMapper.selectById(suggestedId);
            if (isPubliclyUsable(suggested) && aiType.equals(suggested.getTagType())) {
                vo.setSuggestedExistingTagId(suggested.getId());
                vo.setSuggestedExistingTagName(suggested.getTagName());
            }
        }
        return vo;
    }

    private CustomTagClassifyVO buildFallback(String name, int requestedType) {
        Long fallbackId = tagCategoryMapper.selectFallbackCategoryId(requestedType);
        CustomTagClassifyVO vo = new CustomTagClassifyVO();
        vo.setTagName(name);
        vo.setRequestedTagType(requestedType);
        vo.setTagType(requestedType);
        vo.setTypeMismatch(false);
        vo.setAiAvailable(false);
        vo.setConfidence(0D);
        vo.setReason("AI 暂时不可用，已为你选择默认分类，可手动调整");
        if (fallbackId != null) {
            TagCategoryVO category = tagCategoryMapper.selectCategoryVOById(fallbackId);
            if (category != null) {
                vo.setCategoryId(category.getId());
                vo.setCategoryName(category.getCategoryName());
            }
        }
        return vo;
    }

    // ---------- 查重 ----------

    private CustomTagSaveVO reuseExact(Tag existing, Long studentId, Long userId) {
        if (existing.getReviewStatus() != null && existing.getReviewStatus() == REVIEW_REJECTED) {
            throw new BusinessException("该标签已被驳回，请修改名称或补充说明后重新提交");
        }
        if (existing.getReviewStatus() != null && existing.getReviewStatus() == REVIEW_PENDING) {
            Long creator = existing.getCreatedBy();
            if (creator == null || !creator.equals(userId)) {
                throw new BusinessException("该标签正在审核中，暂不可使用");
            }
            studentTagMapper.insertAssociationIgnore(studentId, existing.getId());
            CustomTagSaveVO vo = baseSaveResult(RESULT_ALREADY_PENDING, existing.getTagName(),
                    existing.getTagType(), categoryOf(existing.getCategoryId()));
            vo.setTagId(existing.getId());
            vo.setPending(true);
            vo.setAssociated(true);
            vo.setMessage("该标签仍在审核中，已关联到你的标签");
            return vo;
        }
        if (existing.getStatus() == null || existing.getStatus() != 1) {
            throw new BusinessException("该标签已停用，不能添加");
        }
        studentTagMapper.insertAssociationIgnore(studentId, existing.getId());
        CustomTagSaveVO vo = baseSaveResult(RESULT_REUSED_EXISTING, existing.getTagName(),
                existing.getTagType(), categoryOf(existing.getCategoryId()));
        vo.setTagId(existing.getId());
        vo.setPending(false);
        vo.setAssociated(true);
        vo.setMessage("已使用现有标签「" + existing.getTagName() + "」");
        return vo;
    }

    private Tag findExact(String normalizedName, int tagType) {
        List<Tag> tags = tagAdminMapper.selectAllByType(tagType);
        Tag pending = null;
        for (Tag tag : tags) {
            if (!normalizedName.equals(normalizeNameForCompare(tag.getTagName()))) {
                continue;
            }
            if (tag.getReviewStatus() != null && tag.getReviewStatus() == REVIEW_APPROVED) {
                return tag;
            }
            if (pending == null) {
                pending = tag;
            }
        }
        return pending;
    }

    private Tag findExactApproved(String name, Integer tagType) {
        if (tagType == null) {
            return null;
        }
        String normalized = normalizeNameForCompare(name);
        for (Tag tag : tagAdminMapper.selectAllByType(tagType)) {
            if (isPubliclyUsable(tag)
                    && normalized.equals(normalizeNameForCompare(tag.getTagName()))) {
                return tag;
            }
        }
        return null;
    }

    private Tag findSimilar(String name, int tagType) {
        String normalized = normalizeNameForCompare(name);
        Tag best = null;
        double bestScore = 0D;
        for (Tag tag : tagAdminMapper.selectAllByType(tagType)) {
            if (!isPubliclyUsable(tag)) {
                continue;
            }
            String candidate = normalizeNameForCompare(tag.getTagName());
            if (candidate.equals(normalized)) {
                continue;
            }
            double score = similarity(normalized, candidate);
            if (score >= SIMILARITY_THRESHOLD && score > bestScore) {
                best = tag;
                bestScore = score;
            }
        }
        return best;
    }

    private boolean isPubliclyUsable(Tag tag) {
        return tag != null
                && tag.getReviewStatus() != null && tag.getReviewStatus() == REVIEW_APPROVED
                && tag.getStatus() != null && tag.getStatus() == 1;
    }

    private double similarity(String left, String right) {
        int max = Math.max(left.length(), right.length());
        if (max == 0) {
            return 1D;
        }
        int distance = levenshtein(left, right);
        double score = 1D - (double) distance / max;
        if (left.length() >= 2 && right.length() >= 2
                && (left.contains(right) || right.contains(left))) {
            score = Math.max(score, 0.75D);
        }
        return score;
    }

    private int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            char leftChar = left.charAt(i - 1);
            for (int j = 1; j <= right.length(); j++) {
                int cost = leftChar == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    // ---------- 校验 / 工具 ----------

    private String normalizeAndValidateName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            throw new BusinessException("标签名称不能为空");
        }
        if (name.length() > 50) {
            throw new BusinessException("标签名称不能超过50个字符");
        }
        // 允许中英文、数字、空格与常见标签符号；拒绝 HTML/模板/控制字符
        if (!name.matches("[\\p{L}\\p{N}\\s+\\-#&.'()（）·/]+")) {
            throw new BusinessException("标签名称包含不支持的字符");
        }
        return name;
    }

    private int validateTagType(Integer tagType) {
        if (tagType == null || (tagType != TagType.INTEREST && tagType != TagType.SKILL)) {
            throw new BusinessException("标签类型不合法");
        }
        return tagType;
    }

    private TagCategory requireCategory(Long categoryId, int tagType) {
        TagCategory category = categoryId == null ? null : tagCategoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException("标签分类不存在");
        }
        if (category.getTagType() == null || category.getTagType() != tagType) {
            throw new BusinessException("标签分类与标签类型不一致");
        }
        return category;
    }

    private TagCategoryVO categoryOf(Long categoryId) {
        return categoryId == null ? null : tagCategoryMapper.selectCategoryVOById(categoryId);
    }

    private CustomTagSaveVO baseSaveResult(String result, String name, int tagType,
                                           TagCategory category) {
        CustomTagSaveVO vo = new CustomTagSaveVO();
        vo.setResult(result);
        vo.setTagName(name);
        vo.setTagType(tagType);
        vo.setCategoryId(category == null ? null : category.getId());
        vo.setCategoryName(category == null ? null : category.getCategoryName());
        return vo;
    }

    private CustomTagSaveVO baseSaveResult(String result, String name, int tagType,
                                           TagCategoryVO category) {
        CustomTagSaveVO vo = new CustomTagSaveVO();
        vo.setResult(result);
        vo.setTagName(name);
        vo.setTagType(tagType);
        vo.setCategoryId(category == null ? null : category.getId());
        vo.setCategoryName(category == null ? null : category.getCategoryName());
        return vo;
    }

    private String normalizeNameForCompare(String name) {
        String value = name == null ? "" : name.trim();
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? new ArrayList<>() : list;
    }
}

package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.student.constant.RecommendationScore;
import com.xingong.activitymanage.student.mapper.RecommendationMapper;
import com.xingong.activitymanage.student.service.RecommendationService;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.ActivityConditionRefVO;
import com.xingong.activitymanage.student.vo.ActivityTypeCountVO;
import com.xingong.activitymanage.student.vo.RecommendationVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 个性化推荐服务实现。
 *
 * <p>流程：取候选（已发布/进行中）→ 逐项排除（已报名、已结束、报名资格、时间冲突）
 * → 按统一评分规则打合并生成可读理由 → 按分值降序分页。</p>
 *
 * <p>资格与冲突判断一律复用 {@link RegistrationService}，不在此重写报名规则。</p>
 */
@Service
public class RecommendationServiceImpl implements RecommendationService {

    private final RecommendationMapper recommendationMapper;
    private final StudentTagService studentTagService;
    private final RegistrationService registrationService;

    public RecommendationServiceImpl(RecommendationMapper recommendationMapper,
                                     StudentTagService studentTagService,
                                     RegistrationService registrationService) {
        this.recommendationMapper = recommendationMapper;
        this.studentTagService = studentTagService;
        this.registrationService = registrationService;
    }

    @Override
    public PageResult<RecommendationVO> recommend(PageQuery query) {
        // 身份来自 JWT，接口不接收 studentId，学生只能拿到自己的推荐
        StudentVO student = registrationService.getCurrentStudent();
        Long studentId = student.getId();

        List<ActivityVO> candidates = recommendationMapper.selectCandidates();
        if (candidates == null || candidates.isEmpty()) {
            return PageResult.of(Collections.emptyList(), 0);
        }

        Set<Long> registeredIds = new HashSet<>(nullSafe(recommendationMapper.selectRegisteredActivityIds(studentId)));
        Map<Long, ActivityTypeCountVO> historyByType = historyByType(studentId);

        List<TagVO> interestTags = studentTagService.listTagsOf(studentId, TagType.INTEREST);
        List<TagVO> skillTags = studentTagService.listTagsOf(studentId, TagType.SKILL);

        List<Long> activityIds = new ArrayList<>();
        for (ActivityVO candidate : candidates) {
            activityIds.add(candidate.getId());
        }
        Map<Long, Set<Long>> majorRefs = groupRefs(recommendationMapper.selectMajorConditionRefs(activityIds));
        Map<Long, Set<Long>> gradeRefs = groupRefs(recommendationMapper.selectGradeConditionRefs(activityIds));
        Map<Long, Set<Long>> skillRefs = groupRefs(recommendationMapper.selectSkillConditionRefs(activityIds));

        LocalDateTime now = LocalDateTime.now();
        List<RecommendationVO> scored = new ArrayList<>();
        for (ActivityVO candidate : candidates) {
            // 排除：当前学生已有效报名
            if (registeredIds.contains(candidate.getId())) {
                continue;
            }
            // 排除：已结束（状态机未及时翻转时按结束时间兜底）
            if (candidate.getEndTime() != null && !candidate.getEndTime().isAfter(now)) {
                continue;
            }
            Activity activity = toActivity(candidate);
            // 排除：报名资格未满足（专业/年级/班级/技能）或不在报名时间窗内 —— 复用报名同一套判断
            if (!registrationService.findRegistrationBlockers(activity, student).isEmpty()) {
                continue;
            }
            // 排除：与课表课程或已报名活动时间冲突 —— 复用报名同一套冲突算法
            if (!registrationService.findTimeConflicts(activity, studentId).isEmpty()) {
                continue;
            }
            scored.add(score(candidate, student, interestTags, skillTags, majorRefs, gradeRefs, skillRefs,
                    historyByType));
        }

        scored.sort(Comparator.comparingInt(RecommendationVO::getScore).reversed()
                .thenComparing(RecommendationVO::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(RecommendationVO::getActivityId));

        return PageResult.of(page(scored, query), scored.size());
    }

    // ---------- 评分 ----------

    /**
     * 统一评分入口：分值只来自 {@link RecommendationScore}，每加一分就产出一条对应理由。
     */
    private RecommendationVO score(ActivityVO activity,
                                   StudentVO student,
                                   List<TagVO> interestTags,
                                   List<TagVO> skillTags,
                                   Map<Long, Set<Long>> majorRefs,
                                   Map<Long, Set<Long>> gradeRefs,
                                   Map<Long, Set<Long>> skillRefs,
                                   Map<Long, ActivityTypeCountVO> historyByType) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        // 一、兴趣标签匹配
        for (TagVO tag : interestTags) {
            if (matchesInterest(activity, tag.getTagName())) {
                score += RecommendationScore.INTEREST_MATCH_SCORE;
                reasons.add("与你的兴趣标签「" + tag.getTagName() + "」匹配");
            }
        }

        // 二、技能匹配：活动要求的技能条件与本人技能标签有交集
        List<String> matchedSkills = matchedSkillNames(activity.getId(), skillTags, skillRefs);
        if (!matchedSkills.isEmpty()) {
            score += RecommendationScore.SKILL_MATCH_SCORE;
            reasons.add("与你的技能标签" + quoteJoin(matchedSkills) + "匹配");
        }

        // 三、专业匹配
        if (majorRefs.getOrDefault(activity.getId(), Collections.emptySet()).contains(student.getMajorId())) {
            score += RecommendationScore.MAJOR_MATCH_SCORE;
            reasons.add("与你的专业「" + student.getMajorName() + "」匹配");
        }

        // 四、年级匹配
        if (gradeRefs.getOrDefault(activity.getId(), Collections.emptySet()).contains(student.getGradeId())) {
            score += RecommendationScore.GRADE_MATCH_SCORE;
            reasons.add("与你的年级「" + student.getGradeName() + "」匹配");
        }

        // 五、历史偏好：曾参加过同类型活动
        ActivityTypeCountVO history = activity.getTypeId() == null ? null : historyByType.get(activity.getTypeId());
        if (history != null && history.getCount() != null && history.getCount() > 0) {
            score += RecommendationScore.HISTORY_TYPE_SCORE;
            reasons.add("你曾参加过 " + history.getCount() + " 次「" + history.getTypeName() + "」类活动");
        }

        if (reasons.isEmpty()) {
            reasons.add("该活动没有设置限制条件，全校学生均可报名");
        }

        RecommendationVO vo = new RecommendationVO();
        vo.setActivityId(activity.getId());
        vo.setTitle(activity.getActivityName());
        vo.setTypeId(activity.getTypeId());
        vo.setTypeName(activity.getTypeName());
        vo.setStartTime(activity.getStartTime());
        vo.setEndTime(activity.getEndTime());
        vo.setLocation(activity.getLocation());
        vo.setScore(score);
        vo.setReasons(reasons);
        return vo;
    }

    /**
     * 兴趣匹配：活动类型名包含兴趣标签名，或活动名称/简介中出现该兴趣标签名。
     *
     * <p>现有 24 张表内没有「活动-兴趣标签」关联表，因此兴趣匹配以文本命中为准；
     * 技能维度已由 activity_skill_condition 精确关联，不在此处重复。</p>
     */
    private boolean matchesInterest(ActivityVO activity, String tagName) {
        if (tagName == null || tagName.isBlank()) {
            return false;
        }
        String typeName = activity.getTypeName();
        if (typeName != null && typeName.contains(tagName)) {
            return true;
        }
        String activityName = activity.getActivityName();
        if (activityName != null && activityName.contains(tagName)) {
            return true;
        }
        String description = activity.getDescription();
        return description != null && description.contains(tagName);
    }

    /** 活动技能条件 ∩ 本人技能标签，返回匹配到的标签名（按标签ID排序） */
    private List<String> matchedSkillNames(Long activityId, List<TagVO> skillTags, Map<Long, Set<Long>> skillRefs) {
        Set<Long> required = skillRefs.getOrDefault(activityId, Collections.emptySet());
        if (required.isEmpty() || skillTags.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        for (TagVO tag : skillTags) {
            if (tag.getId() != null && required.contains(tag.getId())) {
                names.add(tag.getTagName());
            }
        }
        return names;
    }

    // ---------- 内部工具 ----------

    /** 历史偏好来源：已结束活动的类型分布，typeId → 统计项 */
    private Map<Long, ActivityTypeCountVO> historyByType(Long studentId) {
        Map<Long, ActivityTypeCountVO> map = new HashMap<>();
        for (ActivityTypeCountVO item : nullSafe(recommendationMapper.selectFinishedTypeDistribution(studentId))) {
            if (item.getTypeId() != null) {
                map.putIfAbsent(item.getTypeId(), item);
            }
        }
        return map;
    }

    /** 条件引用按 activityId 归组：activity_id → 条件ID集合 */
    private Map<Long, Set<Long>> groupRefs(List<ActivityConditionRefVO> refs) {
        Map<Long, Set<Long>> map = new LinkedHashMap<>();
        for (ActivityConditionRefVO ref : nullSafe(refs)) {
            if (ref.getActivityId() == null || ref.getRefId() == null) {
                continue;
            }
            map.computeIfAbsent(ref.getActivityId(), k -> new HashSet<>()).add(ref.getRefId());
        }
        return map;
    }

    /** 候选 VO 转活动实体，供复用报名服务的资格/冲突判断 */
    private Activity toActivity(ActivityVO vo) {
        Activity activity = new Activity();
        BeanUtils.copyProperties(vo, activity);
        return activity;
    }

    private List<RecommendationVO> page(List<RecommendationVO> all, PageQuery query) {
        int from = Math.min(query.getOffset(), all.size());
        int to = Math.min(from + query.getPageSize(), all.size());
        return all.subList(from, to);
    }

    /** 理由文案中的标签并列：与你的技能标签「编程」「算法」匹配 */
    private String quoteJoin(List<String> names) {
        StringBuilder sb = new StringBuilder();
        for (String name : names) {
            sb.append('「').append(name).append('」');
        }
        return sb.toString();
    }

    private <T> List<T> nullSafe(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }
}

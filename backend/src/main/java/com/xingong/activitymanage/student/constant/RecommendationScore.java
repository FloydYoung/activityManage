package com.xingong.activitymanage.student.constant;

/**
 * 个性化推荐评分规则常量（唯一分值来源，避免分值散落在 Controller / Service / Mapper）。
 *
 * <p>总分 = 各项匹配得分之和，每一项都对应 RecommendationVO.reasons 中一条可读的推荐理由，
 * 学生看到的每一条理由都能对应到这里的某个常量。</p>
 */
public final class RecommendationScore {

    /**
     * 兴趣标签匹配上限分值：按学生兴趣标签与活动兴趣标签的 Jaccard 匹配度折算，
     * 100% 匹配贡献 40 分，50% 贡献 20 分。无任一交集时为 0。
     */
    public static final int INTEREST_MATCH_SCORE = 40;

    /** 技能匹配：学生技能标签与活动配置的技能条件存在交集 */
    public static final int SKILL_MATCH_SCORE = 30;

    /** 专业匹配：活动设置了专业条件且学生专业在允许集合内 */
    public static final int MAJOR_MATCH_SCORE = 15;

    /** 年级匹配：活动设置了年级条件且学生年级在允许集合内 */
    public static final int GRADE_MATCH_SCORE = 10;

    /** 历史偏好：学生曾参加过同类型（activity_type）活动 */
    public static final int HISTORY_TYPE_SCORE = 20;

    private RecommendationScore() {
    }
}

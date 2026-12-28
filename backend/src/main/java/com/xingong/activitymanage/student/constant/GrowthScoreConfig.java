package com.xingong.activitymanage.student.constant;

import java.math.BigDecimal;
import java.util.Set;

/**
 * 校园综合发展画像评分配置。
 *
 * <p>所有目标值、权重、活动类型映射集中在这里，避免散落在 Service / Mapper 中。
 * 当前项目没有独立的活动成长维度管理模块，也没有独立的活动成长维度字段，
 * 因此领域维度只能使用现有 {@code activity_type.type_code} 做显式、可审查的映射。</p>
 *
 * <p>映射原则：只使用活动类型编码，不读取活动名称；没有明确编码依据的子指标直接标记为不可用，
 * 由 Service 对剩余指标做权重归一化。活动成果当前只关联活动，上传人只能是管理员/负责人，
 * 不能归属到学生个人，因此实践/创新维度中的成果子指标不参与评分。</p>
 */
public final class GrowthScoreConfig {

    // ---------- 年度 ----------
    public static final int MIN_YEAR = 2000;
    public static final int MAX_YEAR = 2100;

    // ---------- 参与广度 ----------
    public static final int BREADTH_ACTIVITY_TARGET = 8;
    public static final int BREADTH_TYPE_TARGET = 5;
    public static final BigDecimal BREADTH_ACTIVITY_WEIGHT = new BigDecimal("0.60");
    public static final BigDecimal BREADTH_TYPE_WEIGHT = new BigDecimal("0.40");

    // ---------- 参与深度 ----------
    public static final int DEPTH_MONTH_TARGET = 6;
    public static final int DEPTH_ACTIVITY_TARGET = 8;
    public static final BigDecimal DEPTH_MONTH_WEIGHT = new BigDecimal("0.60");
    public static final BigDecimal DEPTH_ACTIVITY_WEIGHT = new BigDecimal("0.40");

    // ---------- 领域维度 ----------
    /**
     * 领域维度的初始目标值。现有活动类型粒度较粗，不设过高的目标；
     * 该值集中配置，后续产品确认后只需改这里。
     */
    public static final int DOMAIN_ACTIVITY_TARGET = 4;

    /**
     * 实践类：只有“学科竞赛”具备明确的活动类型编码依据。
     * 志愿服务虽也可视为社会实践，但已完整映射到社会责任维度，避免同一活动在两个领域重复计分。
     */
    public static final Set<String> PRACTICE_TYPE_CODES = Set.of("COMPETITION");

    /**
     * 创新探索：现有字典没有独立的“创新创业”类型，但有“学术讲座”和“学科竞赛”
     * 两类明确的学术科技活动，因此合并为“学术科技类活动参与”这一个可靠子指标。
     */
    public static final Set<String> INNOVATION_TYPE_CODES = Set.of("LECTURE", "COMPETITION");

    /**
     * 文化素养：现有字典没有独立的文化艺术/人文交流类型，只有“文体活动”。
     * 按“校园文体活动参与”作为可审查的代理指标，不能扩写为文化艺术能力。
     */
    public static final Set<String> CULTURE_TYPE_CODES = Set.of("SPORTS");

    /**
     * 社会责任：志愿服务是唯一明确的社会责任类活动类型。
     */
    public static final Set<String> RESPONSIBILITY_TYPE_CODES = Set.of("VOLUNTEER");

    /** 年级平均最少样本数（排除当前学生后） */
    public static final int MIN_GRADE_SAMPLE = 10;

    // ---------- 维度编码 ----------
    public static final String CODE_BREADTH = "participation_breadth";
    public static final String CODE_DEPTH = "participation_depth";
    public static final String CODE_PRACTICE = "practice_ability";
    public static final String CODE_INNOVATION = "innovation_exploration";
    public static final String CODE_CULTURE = "cultural_literacy";
    public static final String CODE_RESPONSIBILITY = "social_responsibility";

    private GrowthScoreConfig() {
    }
}

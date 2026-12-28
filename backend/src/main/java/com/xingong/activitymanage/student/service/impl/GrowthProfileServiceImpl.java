package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.student.constant.GrowthScoreConfig;
import com.xingong.activitymanage.student.dto.GrowthAggregateDTO;
import com.xingong.activitymanage.student.dto.GrowthTypeCountDTO;
import com.xingong.activitymanage.student.mapper.GrowthProfileMapper;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.vo.GrowthDimensionAverageVO;
import com.xingong.activitymanage.student.vo.GrowthDimensionVO;
import com.xingong.activitymanage.student.vo.GrowthGradeAverageVO;
import com.xingong.activitymanage.student.vo.GrowthIndicatorVO;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import com.xingong.activitymanage.student.vo.GrowthTypeDistributionVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 校园综合发展画像实现。
 *
 * <p>所有分数均由真实签到参与记录计算；没有可靠数据来源的子指标不参与评分，
 * 剩余指标权重按比例归一化。活动成果无法归属到学生个人，因此不参与实践/创新评分。</p>
 */
@Service
public class GrowthProfileServiceImpl implements GrowthProfileService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal ONE = new BigDecimal("1.00");

    private static final List<DimensionMeta> DIMENSIONS = List.of(
            new DimensionMeta(GrowthScoreConfig.CODE_BREADTH, "参与广度"),
            new DimensionMeta(GrowthScoreConfig.CODE_DEPTH, "参与深度"),
            new DimensionMeta(GrowthScoreConfig.CODE_PRACTICE, "实践能力"),
            new DimensionMeta(GrowthScoreConfig.CODE_INNOVATION, "创新探索"),
            new DimensionMeta(GrowthScoreConfig.CODE_CULTURE, "文化素养"),
            new DimensionMeta(GrowthScoreConfig.CODE_RESPONSIBILITY, "社会责任")
    );

    private final GrowthProfileMapper growthProfileMapper;
    private final RegistrationService registrationService;

    public GrowthProfileServiceImpl(GrowthProfileMapper growthProfileMapper,
                                    RegistrationService registrationService) {
        this.growthProfileMapper = growthProfileMapper;
        this.registrationService = registrationService;
    }

    @Override
    public GrowthProfileVO getProfile(Integer year) {
        return getProfileForStudent(registrationService.getCurrentStudent(), year);
    }

    @Override
    public GrowthProfileVO getProfileForStudent(StudentVO student, Integer year) {
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        int resolvedYear = resolveYear(year);
        Long studentId = student.getId();

        LocalDateTime yearStart = LocalDate.of(resolvedYear, 1, 1).atStartOfDay();
        LocalDateTime yearEnd = yearStart.plusYears(1);
        int elapsedMonths = elapsedMonths(resolvedYear);

        GrowthAggregateDTO aggregate = zeroIfNull(growthProfileMapper.selectStudentAggregate(
                studentId, yearStart, yearEnd));
        List<GrowthTypeCountDTO> typeCounts = safeList(growthProfileMapper.selectStudentTypeCounts(
                studentId, yearStart, yearEnd));
        Map<String, Long> personalByCode = toCodeMap(typeCounts);
        Map<String, Long> opportunityByCode = toCodeMap(
                safeList(growthProfileMapper.selectOpportunityTypeCounts(yearStart, yearEnd)));

        StudentMetrics metrics = new StudentMetrics(
                aggregate.getActivityCount(), typeCounts.size(), aggregate.getMonthCount(), personalByCode);
        List<GrowthDimensionVO> dimensions = buildDimensions(metrics, opportunityByCode, elapsedMonths);

        GrowthProfileVO vo = new GrowthProfileVO();
        vo.setYear(resolvedYear);
        vo.setGrade(student.getGradeName());
        vo.setTotalParticipatedActivities(aggregate.getActivityCount());
        vo.setActivityTypeCount(typeCounts.size());
        vo.setDimensions(dimensions);
        vo.setActivityTypeDistribution(buildDistribution(typeCounts, aggregate.getActivityCount()));
        vo.setGradeAverage(buildGradeAverage(student, yearStart, yearEnd, elapsedMonths, opportunityByCode));
        vo.setDataStatus(dataStatus(dimensions));
        return vo;
    }

    // ---------- 年度 ----------

    private int resolveYear(Integer year) {
        if (year == null) {
            return LocalDate.now().getYear();
        }
        if (year < GrowthScoreConfig.MIN_YEAR || year > GrowthScoreConfig.MAX_YEAR) {
            throw new BusinessException("统计年份不合法，应为 "
                    + GrowthScoreConfig.MIN_YEAR + "~" + GrowthScoreConfig.MAX_YEAR);
        }
        return year;
    }

    /**
     * 当前自然年只把已经经过的月份计入分母；往年按完整 12 个月处理；未来年份为 0。
     */
    private int elapsedMonths(int year) {
        int currentYear = LocalDate.now().getYear();
        if (year < currentYear) {
            return 12;
        }
        if (year > currentYear) {
            return 0;
        }
        return LocalDate.now().getMonthValue();
    }

    // ---------- 六维评分 ----------

    private List<GrowthDimensionVO> buildDimensions(StudentMetrics metrics,
                                                    Map<String, Long> opportunity,
                                                    int elapsedMonths) {
        boolean anyOpportunity = !opportunity.isEmpty();
        List<GrowthDimensionVO> dimensions = new ArrayList<>();
        dimensions.add(buildBreadth(metrics, anyOpportunity));
        dimensions.add(buildDepth(metrics, anyOpportunity, elapsedMonths));
        dimensions.add(buildDomain(
                GrowthScoreConfig.CODE_PRACTICE, "实践能力",
                GrowthScoreConfig.PRACTICE_TYPE_CODES, metrics, opportunity,
                "实践类活动参与数",
                "活动成果只关联活动、上传人为管理员/负责人，无法归属学生，成果指标不参与评分；已按活动参与归一化。"));
        dimensions.add(buildDomain(
                GrowthScoreConfig.CODE_INNOVATION, "创新探索",
                GrowthScoreConfig.INNOVATION_TYPE_CODES, metrics, opportunity,
                "学术科技类活动参与数",
                "现有字典无独立创新创业类型；按学术讲座+学科竞赛的学术科技参与统计，成果指标不可用，已归一化。"));
        dimensions.add(buildDomain(
                GrowthScoreConfig.CODE_CULTURE, "文化素养",
                GrowthScoreConfig.CULTURE_TYPE_CODES, metrics, opportunity,
                "校园文体活动参与数",
                "现有字典无独立文化艺术/人文交流类型；按文体活动参与统计，不能解释为文化艺术能力。"));
        dimensions.add(buildDomain(
                GrowthScoreConfig.CODE_RESPONSIBILITY, "社会责任",
                GrowthScoreConfig.RESPONSIBILITY_TYPE_CODES, metrics, opportunity,
                "志愿服务活动参与数",
                "现有字典无独立公益活动/社会实践类型；按志愿服务参与统计，不能解释为社会责任感测评。"));
        return dimensions;
    }

    private GrowthDimensionVO buildBreadth(StudentMetrics metrics, boolean anyOpportunity) {
        if (!anyOpportunity && metrics.activityCount() <= 0) {
            return unavailable(GrowthScoreConfig.CODE_BREADTH, "参与广度",
                    "统计年度内没有可参与的活动，无法计算参与广度");
        }
        List<GrowthIndicatorVO> indicators = new ArrayList<>();
        indicators.add(indicator("实际参与活动数", metrics.activityCount(),
                GrowthScoreConfig.BREADTH_ACTIVITY_TARGET, GrowthScoreConfig.BREADTH_ACTIVITY_WEIGHT));
        indicators.add(indicator("参与活动类型数", metrics.typeCount(),
                GrowthScoreConfig.BREADTH_TYPE_TARGET, GrowthScoreConfig.BREADTH_TYPE_WEIGHT));
        return combine(GrowthScoreConfig.CODE_BREADTH, "参与广度", indicators, null);
    }

    private GrowthDimensionVO buildDepth(StudentMetrics metrics, boolean anyOpportunity, int elapsedMonths) {
        if (!anyOpportunity && metrics.activityCount() <= 0) {
            return unavailable(GrowthScoreConfig.CODE_DEPTH, "参与深度",
                    "统计年度内没有可参与的活动，无法计算参与深度");
        }
        List<GrowthIndicatorVO> indicators = new ArrayList<>();
        int monthTarget = Math.min(GrowthScoreConfig.DEPTH_MONTH_TARGET, elapsedMonths);
        String note = null;
        if (monthTarget > 0) {
            indicators.add(indicator("有参与记录的月份数", metrics.monthCount(), monthTarget,
                    GrowthScoreConfig.DEPTH_MONTH_WEIGHT));
            if (monthTarget < GrowthScoreConfig.DEPTH_MONTH_TARGET) {
                note = "统计年度尚未经过全部月份，月份目标按已过月份调整为 " + monthTarget + " 个月";
            }
        } else {
            note = "统计年度尚未开始，月份指标不可用，已按参与频率归一化";
        }
        indicators.add(indicator("实际参与活动数", metrics.activityCount(),
                GrowthScoreConfig.DEPTH_ACTIVITY_TARGET, GrowthScoreConfig.DEPTH_ACTIVITY_WEIGHT));
        return combine(GrowthScoreConfig.CODE_DEPTH, "参与深度", indicators, note);
    }

    private GrowthDimensionVO buildDomain(String code,
                                          String name,
                                          Set<String> typeCodes,
                                          StudentMetrics metrics,
                                          Map<String, Long> opportunity,
                                          String indicatorName,
                                          String note) {
        long count = sumCodes(metrics.countByCode(), typeCodes);
        boolean available = anyTypeOpportunity(opportunity, typeCodes) || count > 0;
        if (!available) {
            return unavailable(code, name, "统计年度内没有可参与的相关活动，无法计算" + name);
        }
        GrowthIndicatorVO indicator = indicator(indicatorName, count,
                GrowthScoreConfig.DOMAIN_ACTIVITY_TARGET, ONE);
        return combine(code, name, List.of(indicator), note);
    }

    /**
     * 合并子指标：剔除 score 为 null 的不可用指标，剩余指标权重归一化后加权。
     * 全部不可用时返回 score=null、available=false，不能当成 0 分。
     */
    private GrowthDimensionVO combine(String code, String name,
                                      List<GrowthIndicatorVO> indicators,
                                      String note) {
        List<GrowthIndicatorVO> usable = new ArrayList<>();
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (GrowthIndicatorVO item : indicators) {
            if (item.getScore() != null && item.getWeight() != null
                    && item.getWeight().signum() > 0) {
                usable.add(item);
                totalWeight = totalWeight.add(item.getWeight());
            }
        }
        if (usable.isEmpty() || totalWeight.signum() == 0) {
            return unavailable(code, name, "没有可用的有效指标");
        }

        BigDecimal weighted = BigDecimal.ZERO;
        for (GrowthIndicatorVO item : usable) {
            BigDecimal normalized = item.getWeight()
                    .divide(totalWeight, 6, RoundingMode.HALF_UP);
            weighted = weighted.add(item.getScore().multiply(normalized));
            item.setWeight(normalized.setScale(2, RoundingMode.HALF_UP));
        }

        GrowthDimensionVO vo = new GrowthDimensionVO();
        vo.setCode(code);
        vo.setName(name);
        vo.setAvailable(true);
        vo.setScore(weighted.setScale(2, RoundingMode.HALF_UP).min(HUNDRED));
        vo.setIndicators(usable);
        vo.setNote(note);
        return vo;
    }

    private GrowthIndicatorVO indicator(String name, long value, int target, BigDecimal weight) {
        GrowthIndicatorVO vo = new GrowthIndicatorVO();
        vo.setName(name);
        vo.setValue(value);
        vo.setTarget(target);
        vo.setScore(score(value, target));
        vo.setWeight(weight);
        return vo;
    }

    /** 目标值封顶 100；target<=0 时该指标不可用。 */
    private BigDecimal score(long value, int target) {
        if (target <= 0) {
            return null;
        }
        BigDecimal raw = BigDecimal.valueOf(value)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(target), 4, RoundingMode.HALF_UP);
        return raw.min(HUNDRED).setScale(2, RoundingMode.HALF_UP);
    }

    private GrowthDimensionVO unavailable(String code, String name, String note) {
        GrowthDimensionVO vo = new GrowthDimensionVO();
        vo.setCode(code);
        vo.setName(name);
        vo.setAvailable(false);
        vo.setScore(null);
        vo.setIndicators(Collections.emptyList());
        vo.setNote(note);
        return vo;
    }

    // ---------- 饼图 ----------

    private List<GrowthTypeDistributionVO> buildDistribution(List<GrowthTypeCountDTO> rows, long total) {
        if (total <= 0 || rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<GrowthTypeDistributionVO> result = new ArrayList<>();
        BigDecimal allocated = ZERO;
        for (int i = 0; i < rows.size(); i++) {
            GrowthTypeCountDTO row = rows.get(i);
            BigDecimal percentage;
            if (i == rows.size() - 1) {
                // 最后一项用 100 减去已分配值，保证百分比相加为 100.00
                percentage = HUNDRED.subtract(allocated).setScale(2, RoundingMode.HALF_UP);
            } else {
                percentage = BigDecimal.valueOf(row.getActivityCount())
                        .multiply(HUNDRED)
                        .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
            }
            if (percentage.signum() < 0) {
                percentage = ZERO;
            }
            GrowthTypeDistributionVO item = new GrowthTypeDistributionVO();
            item.setTypeId(row.getTypeId());
            item.setTypeName(row.getTypeName() == null ? "未分类" : row.getTypeName());
            item.setActivityCount(row.getActivityCount());
            item.setPercentage(percentage);
            result.add(item);
            allocated = allocated.add(percentage);
        }
        return result;
    }

    // ---------- 年级平均 ----------

    private GrowthGradeAverageVO buildGradeAverage(StudentVO student,
                                                   LocalDateTime yearStart,
                                                   LocalDateTime yearEnd,
                                                   int elapsedMonths,
                                                   Map<String, Long> opportunity) {
        GrowthGradeAverageVO vo = new GrowthGradeAverageVO();
        vo.setDimensions(emptyGradeDimensions());
        String gradeName = student.getGradeName();
        if (gradeName == null || gradeName.isBlank()) {
            vo.setAvailable(false);
            vo.setSampleCount(0);
            return vo;
        }

        List<Long> studentIds = safeList(growthProfileMapper.selectCohortStudentIds(
                gradeName, student.getId()));
        vo.setSampleCount(studentIds.size());
        if (studentIds.isEmpty()) {
            vo.setAvailable(false);
            return vo;
        }

        Map<Long, GrowthAggregateDTO> aggregateMap = new LinkedHashMap<>();
        for (GrowthAggregateDTO item : safeList(growthProfileMapper.selectCohortAggregates(
                studentIds, yearStart, yearEnd))) {
            if (item.getStudentId() != null) {
                aggregateMap.put(item.getStudentId(), item);
            }
        }
        Map<Long, List<GrowthTypeCountDTO>> typeMap = new LinkedHashMap<>();
        for (GrowthTypeCountDTO item : safeList(growthProfileMapper.selectCohortTypeCounts(
                studentIds, yearStart, yearEnd))) {
            if (item.getStudentId() != null) {
                typeMap.computeIfAbsent(item.getStudentId(), key -> new ArrayList<>()).add(item);
            }
        }

        Map<String, BigDecimal> scoreSums = new LinkedHashMap<>();
        Map<String, Integer> scoreCounts = new LinkedHashMap<>();
        for (Long studentId : studentIds) {
            GrowthAggregateDTO aggregate = aggregateMap.getOrDefault(studentId, zeroAggregate());
            List<GrowthTypeCountDTO> typeCounts = typeMap.getOrDefault(studentId, Collections.emptyList());
            StudentMetrics metrics = new StudentMetrics(
                    aggregate.getActivityCount(), typeCounts.size(), aggregate.getMonthCount(),
                    toCodeMap(typeCounts));
            for (GrowthDimensionVO dimension : buildDimensions(metrics, opportunity, elapsedMonths)) {
                if (dimension.getScore() != null) {
                    scoreSums.merge(dimension.getCode(), dimension.getScore(), BigDecimal::add);
                    scoreCounts.merge(dimension.getCode(), 1, Integer::sum);
                }
            }
        }

        // 样本数达标只是展示前提；如果所有维度都没有有效得分，也没有可展示的平均值
        boolean available = studentIds.size() >= GrowthScoreConfig.MIN_GRADE_SAMPLE
                && !scoreSums.isEmpty();
        vo.setAvailable(available);
        List<GrowthDimensionAverageVO> dimensions = new ArrayList<>();
        for (DimensionMeta meta : DIMENSIONS) {
            GrowthDimensionAverageVO item = new GrowthDimensionAverageVO();
            item.setCode(meta.code());
            int count = scoreCounts.getOrDefault(meta.code(), 0);
            item.setSampleCount(count);
            if (available && count > 0) {
                item.setScore(scoreSums.get(meta.code())
                        .divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP));
            } else {
                item.setScore(null);
            }
            dimensions.add(item);
        }
        vo.setDimensions(dimensions);
        return vo;
    }

    private List<GrowthDimensionAverageVO> emptyGradeDimensions() {
        List<GrowthDimensionAverageVO> dimensions = new ArrayList<>();
        for (DimensionMeta meta : DIMENSIONS) {
            GrowthDimensionAverageVO item = new GrowthDimensionAverageVO();
            item.setCode(meta.code());
            item.setScore(null);
            item.setSampleCount(0);
            dimensions.add(item);
        }
        return dimensions;
    }

    // ---------- 工具 ----------

    private Map<String, Long> toCodeMap(List<GrowthTypeCountDTO> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (GrowthTypeCountDTO row : rows) {
            if (row.getTypeCode() != null) {
                map.merge(row.getTypeCode(), row.getActivityCount(), Long::sum);
            }
        }
        return map;
    }

    private long sumCodes(Map<String, Long> values, Set<String> codes) {
        long sum = 0;
        for (String code : codes) {
            sum += values.getOrDefault(code, 0L);
        }
        return sum;
    }

    private boolean anyTypeOpportunity(Map<String, Long> opportunity, Set<String> codes) {
        for (String code : codes) {
            if (opportunity.getOrDefault(code, 0L) > 0) {
                return true;
            }
        }
        return false;
    }

    private String dataStatus(List<GrowthDimensionVO> dimensions) {
        long available = dimensions.stream().filter(GrowthDimensionVO::isAvailable).count();
        if (available == 0) {
            return "EMPTY";
        }
        if (available == dimensions.size()) {
            return "AVAILABLE";
        }
        return "PARTIAL";
    }

    private GrowthAggregateDTO zeroIfNull(GrowthAggregateDTO value) {
        return value == null ? zeroAggregate() : value;
    }

    private GrowthAggregateDTO zeroAggregate() {
        GrowthAggregateDTO zero = new GrowthAggregateDTO();
        zero.setActivityCount(0);
        zero.setTypeCount(0);
        zero.setMonthCount(0);
        return zero;
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private record StudentMetrics(long activityCount,
                                  int typeCount,
                                  long monthCount,
                                  Map<String, Long> countByCode) {
    }

    private record DimensionMeta(String code, String name) {
    }
}

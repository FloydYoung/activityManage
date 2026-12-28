package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.xingong.activitymanage.common.exception.BusinessException;
import jakarta.validation.Valid;
import com.xingong.activitymanage.activity.venue.VenueModels.Need;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

public record ApplicationForm(
        Boolean needsFunding, @Pattern(regexp="ADVANCE|REIMBURSEMENT") String fundingMode,
        boolean forceParticipation, @Pattern(regexp="CHECK_IN_ONLY|CHECK_IN_OUT") String attendanceMode,
        @Size(max=1000) List<@Valid @NotNull Target> participationScopes,
        @NotBlank @Size(max=200) String title, Long activityTypeId, @NotNull Long hostOrganizationId,
        @NotNull @Size(max=100) List<@NotNull Long> undertakingOrganizationIds,
        @Size(max=200) String location, @Positive Integer participants,
        LocalDateTime preparationStart, LocalDateTime preparationEnd, LocalDateTime startTime,
        LocalDateTime endTime, LocalDateTime completionTime,
        @Size(max=5000) String theme, @Size(max=5000) String background, @Size(max=5000) String purpose,
        @Size(max=5000) String significance, @Size(max=5000) String content, @Size(max=5000) String format,
        @Size(max=10000) String implementationPlan, @Size(max=5000) String expectedOutcomes,
        @Size(max=5000) String emergencyPlan,
        @NotNull @Size(max=100) List<@Valid @NotNull Stage> schedules,
        @NotNull @Size(max=100) List<@Valid @NotNull Task> tasks,
        @NotNull @Size(max=100) List<@Valid @NotNull Budget> budgets,
        @Size(max=20) List<@Valid @NotNull Need> venues) {

    public ApplicationForm {
        if (attendanceMode==null) attendanceMode="CHECK_IN_ONLY";
        participationScopes = forceParticipation && participationScopes != null
                ? new java.util.ArrayList<>(participationScopes) : new java.util.ArrayList<>();
        if (needsFunding==null) needsFunding=budgets!=null && budgets.stream().anyMatch(b->b!=null && b.unitPrice()!=null && b.unitPrice().signum()>0);
        if (fundingMode==null) fundingMode="REIMBURSEMENT";
        if (venues==null) venues=List.of();
    }

    public record Target(@NotBlank String scopeType, @NotNull Long organizationId,
                         Long classId, String name) {
        String key() { return scopeType + ":" + organizationId + ":" + classId; }
    }

    public record Stage(@Size(max=100) String name, LocalDateTime start, LocalDateTime end,
                        @Size(max=2000) String work, boolean execution) {}
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties("deadline")
    public record Task(@Size(max=100) String team, @Size(max=200) String name, Long ownerId,
                       @Size(max=2000) String duties) {}
    public record Budget(@NotBlank @Size(max=200) String item, @NotNull @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING) BigDecimal quantity,
                         @NotBlank @Size(max=32) String unit, @NotNull @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING) BigDecimal unitPrice,
                         @Size(max=500) String purpose, @Size(max=500) String remark) {
        @JsonProperty(access=JsonProperty.Access.READ_ONLY)
        public BigDecimal getAmount() {
            check(quantity != null && quantity.signum() > 0 && quantity.scale() >= 0 && quantity.scale() <= 2
                    && quantity.compareTo(new BigDecimal("100000000")) < 0, "数量必须大于零，最多两位小数且整数不超过8位");
            check(unitPrice != null && unitPrice.signum() >= 0 && unitPrice.scale() >= 0 && unitPrice.scale() <= 2
                    && unitPrice.compareTo(new BigDecimal("1000000000000")) < 0, "单价必须非负，最多两位小数且整数不超过12位");
            return quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
        }
    }

    public BigDecimal total() {
        BigDecimal total = budgets.stream().map(Budget::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        check(total.precision() <= 18, "预算超出金额范围");
        return total;
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new BusinessException(message);
    }

    private static boolean filled(String... fields) {
        for (String s : fields) if (s == null || s.isBlank()) return false;
        return true;
    }

    private static void order(LocalDateTime a, LocalDateTime b) {
        check(a == null || b == null || a.isBefore(b), "开始时间必须早于结束时间");
    }

    private void within(LocalDateTime time) {
        if (time == null) return;
        check((preparationStart == null || !time.isBefore(preparationStart))
                && (completionTime == null || !time.isAfter(completionTime)), "计划超出了筹备至总结的时间范围");
    }

    public void validate(boolean submit) {
        check(needsFunding || total().signum()==0,"不申请经费时请先移除正金额预算");
        check(venues.stream().map(Need::venueId).distinct().count()==venues.size(),"同一场地不能重复申请");
        order(preparationStart, preparationEnd);
        order(startTime, endTime);
        if (preparationStart != null && startTime != null) order(preparationStart, startTime);
        check(preparationEnd == null || startTime == null || !preparationEnd.isAfter(startTime), "筹备结束时间不能晚于活动开始");
        within(endTime);
        within(preparationEnd);
        if (submit) {
            check(activityTypeId != null && participants != null && participants > 0
                    && (!venues.isEmpty() || filled(location)) && filled(title, theme, background, purpose, significance, content, format,
                    implementationPlan, expectedOutcomes, emergencyPlan), "请补全基本信息及实施方案各项内容");
            check(preparationStart != null && preparationEnd != null && startTime != null
                    && endTime != null && completionTime != null, "请补全筹备、活动和总结时间");
            check(!tasks.isEmpty(), "请填写人员分工");
            check(!needsFunding || total().signum()>0,"申请经费须填写正金额预算");
            if(needsFunding) for (Budget b : budgets) check(filled(b.purpose), "请填写预算用途");
        }
        int execution = 0;
        for (Stage stage : schedules) {
            order(stage.start, stage.end);
            within(stage.start);
            within(stage.end);
            if (submit) check(stage.start != null && stage.end != null && filled(stage.name, stage.work), "请补全计划阶段");
            if (stage.execution) {
                execution++;
                check((stage.start == null || startTime == null || startTime.equals(stage.start))
                        && (stage.end == null || endTime == null || endTime.equals(stage.end)), "实施阶段须与活动起止时间一致");
            }
        }
        check(execution <= 1 && (!submit || execution == 1), "请指定一个活动实施阶段");
        for (Task task : tasks) {
            if (submit) check(task.ownerId != null && filled(task.team, task.name, task.duties),
                    "请补全工作小组、任务、负责人、职责");
        }
    }
}

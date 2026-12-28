package com.xingong.activitymanage.ai.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 活动策划完整方案（12 个部分），仅作为建议，不自动创建/审核/发布活动。
 */
public class AiActivityPlanDetailVO {

    private String activityName;
    private String backgroundAndPurpose;
    private String activityDescription;
    private String targetAudience;
    private TimeLocation timeAndLocation;
    private List<ProcessStep> activityProcess;
    private List<Staffing> staffing;
    private List<Material> materials;
    private List<BudgetItem> budgetSuggestions;
    private String promotionPlan;
    private String riskAndEmergencyPlan;
    private String evaluationMethod;

    public String getActivityName() { return activityName; }
    public void setActivityName(String activityName) { this.activityName = activityName; }
    public String getBackgroundAndPurpose() { return backgroundAndPurpose; }
    public void setBackgroundAndPurpose(String backgroundAndPurpose) { this.backgroundAndPurpose = backgroundAndPurpose; }
    public String getActivityDescription() { return activityDescription; }
    public void setActivityDescription(String activityDescription) { this.activityDescription = activityDescription; }
    public String getTargetAudience() { return targetAudience; }
    public void setTargetAudience(String targetAudience) { this.targetAudience = targetAudience; }
    public TimeLocation getTimeAndLocation() { return timeAndLocation; }
    public void setTimeAndLocation(TimeLocation timeAndLocation) { this.timeAndLocation = timeAndLocation; }
    public List<ProcessStep> getActivityProcess() { return activityProcess; }
    public void setActivityProcess(List<ProcessStep> activityProcess) { this.activityProcess = activityProcess; }
    public List<Staffing> getStaffing() { return staffing; }
    public void setStaffing(List<Staffing> staffing) { this.staffing = staffing; }
    public List<Material> getMaterials() { return materials; }
    public void setMaterials(List<Material> materials) { this.materials = materials; }
    public List<BudgetItem> getBudgetSuggestions() { return budgetSuggestions; }
    public void setBudgetSuggestions(List<BudgetItem> budgetSuggestions) { this.budgetSuggestions = budgetSuggestions; }
    public String getPromotionPlan() { return promotionPlan; }
    public void setPromotionPlan(String promotionPlan) { this.promotionPlan = promotionPlan; }
    public String getRiskAndEmergencyPlan() { return riskAndEmergencyPlan; }
    public void setRiskAndEmergencyPlan(String riskAndEmergencyPlan) { this.riskAndEmergencyPlan = riskAndEmergencyPlan; }
    public String getEvaluationMethod() { return evaluationMethod; }
    public void setEvaluationMethod(String evaluationMethod) { this.evaluationMethod = evaluationMethod; }

    public static class TimeLocation {
        private String time;
        private String location;

        public String getTime() { return time; }
        public void setTime(String time) { this.time = time; }
        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }
    }

    public static class ProcessStep {
        private String stage;
        private String time;
        private String content;

        public String getStage() { return stage; }
        public void setStage(String stage) { this.stage = stage; }
        public String getTime() { return time; }
        public void setTime(String time) { this.time = time; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    public static class Staffing {
        private String role;
        private String responsibility;

        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getResponsibility() { return responsibility; }
        public void setResponsibility(String responsibility) { this.responsibility = responsibility; }
    }

    public static class Material {
        private String item;
        private String quantity;
        private String note;

        public String getItem() { return item; }
        public void setItem(String item) { this.item = item; }
        public String getQuantity() { return quantity; }
        public void setQuantity(String quantity) { this.quantity = quantity; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }

    public static class BudgetItem {
        private String item;
        private String quantity;
        private BigDecimal amount;
        private String note;

        public String getItem() { return item; }
        public void setItem(String item) { this.item = item; }
        public String getQuantity() { return quantity; }
        public void setQuantity(String quantity) { this.quantity = quantity; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }
}

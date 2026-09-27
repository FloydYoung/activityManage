package com.xingong.activitymanage.activity.vo;

import java.util.List;

/**
 * 报名冲突预检结果（学生本人）。
 *
 * <p>hasSchedule=false 表示该学生尚未导入课表，课程冲突无从判断，
 * 此与「已导入课表且无冲突」是两种不同状态，前端需区分提示。</p>
 */
public class ConflictCheckVO {

    /** 是否已导入课表 */
    private Boolean hasSchedule;
    /** 冲突列表（课表课程冲突在前，已报名活动冲突在后；空表示可正常报名） */
    private List<ConflictVO> conflicts;

    public Boolean getHasSchedule() {
        return hasSchedule;
    }

    public void setHasSchedule(Boolean hasSchedule) {
        this.hasSchedule = hasSchedule;
    }

    public List<ConflictVO> getConflicts() {
        return conflicts;
    }

    public void setConflicts(List<ConflictVO> conflicts) {
        this.conflicts = conflicts;
    }
}

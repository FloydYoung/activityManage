package com.xingong.activitymanage.activity.vo.dashboard;

/**
 * 报名时间热力项：星期（1=周一…7=周日）× 时段（0=上午,1=下午,2=晚上）。
 */
public class HeatmapItemVO {

    private Integer weekday;
    private Integer slot;
    private Long value;

    public Integer getWeekday() {
        return weekday;
    }

    public void setWeekday(Integer weekday) {
        this.weekday = weekday;
    }

    public Integer getSlot() {
        return slot;
    }

    public void setSlot(Integer slot) {
        this.slot = slot;
    }

    public Long getValue() {
        return value;
    }

    public void setValue(Long value) {
        this.value = value;
    }
}

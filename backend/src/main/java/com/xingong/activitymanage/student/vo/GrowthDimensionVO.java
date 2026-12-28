package com.xingong.activitymanage.student.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 单个成长维度结果。
 *
 * <p>score 为 null 表示数据不足，前端必须与 0 分区分；available=false 时不要绘制该维度分数。</p>
 */
public class GrowthDimensionVO {

    private String code;
    private String name;
    private BigDecimal score;
    private boolean available;
    private List<GrowthIndicatorVO> indicators;
    private String note;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public List<GrowthIndicatorVO> getIndicators() {
        return indicators;
    }

    public void setIndicators(List<GrowthIndicatorVO> indicators) {
        this.indicators = indicators;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}

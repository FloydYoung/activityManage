package com.xingong.activitymanage.activity.vo;

/**
 * 评价评分分布的一项：评分值及对应评价数量。
 */
public class EvaluationRatingCountVO {

    private Integer rating;
    private Long count;

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public Long getCount() {
        return count;
    }

    public void setCount(Long count) {
        this.count = count;
    }
}

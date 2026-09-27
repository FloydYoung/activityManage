package com.xingong.activitymanage.activity.vo;

/**
 * 单条时间冲突（报名预检结果项）。
 *
 * <p>message 与报名被拒绝时的提示文案完全一致，保证「预检看到的」与「提交时的」结果一致。</p>
 */
public class ConflictVO {

    /** 冲突类型：COURSE=与课表课程冲突，ACTIVITY=与已报名活动冲突 */
    public static final String TYPE_COURSE = "COURSE";
    /** 冲突类型：已报名活动 */
    public static final String TYPE_ACTIVITY = "ACTIVITY";

    private String type;
    /** 课程名 / 活动名 */
    private String name;
    /** 课程：星期一 第1-4节 · 教室；活动：起止时间 */
    private String detail;
    /** 完整提示文案 */
    private String message;

    public ConflictVO() {
    }

    public ConflictVO(String type, String name, String detail, String message) {
        this.type = type;
        this.name = name;
        this.detail = detail;
        this.message = message;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

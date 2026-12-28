package com.xingong.activitymanage.schedule.constant;

/**
 * 课表相关常量
 */
public final class ScheduleConstants {

    /** 周类型：全部（指定区间内每周有效） */
    public static final int WEEK_TYPE_ALL = 0;
    /** 周类型：单周 */
    public static final int WEEK_TYPE_ODD = 1;
    /** 周类型：双周 */
    public static final int WEEK_TYPE_EVEN = 2;

    /** 导入状态：待处理 */
    public static final int IMPORT_PENDING = 0;
    /** 导入状态：处理中 */
    public static final int IMPORT_PROCESSING = 1;
    /** 导入状态：成功 */
    public static final int IMPORT_SUCCESS = 2;
    /** 导入状态：部分成功 */
    public static final int IMPORT_PARTIAL = 3;
    /** 导入状态：失败 */
    public static final int IMPORT_FAILED = 4;

    /** 慈溪校区（本阶段唯一支持校区） */
    public static final String CAMPUS_CIXI = "慈溪校区";

    private ScheduleConstants() {
    }
}

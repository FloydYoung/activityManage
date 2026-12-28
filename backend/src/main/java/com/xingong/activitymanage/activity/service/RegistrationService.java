package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationStatsVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.vo.StudentVO;

import java.util.List;

/**
 * 活动报名服务
 */
public interface RegistrationService {
    void enrollAmendment(com.xingong.activitymanage.activity.entity.Activity activity);
    void enrollOnPublication(Activity activity);

    /** 学生报名 */
    void register(Long activityId);

    /** 取消报名（有效报名或延期后的待确认报名） */
    void cancel(Long activityId);

    /** 活动延期后，学生确认继续参加（status 2 → 1） */
    void confirm(Long activityId);

    /** 管理员/当前活动负责人代取消有效报名（仅 status=1） */
    void cancelByManager(Long activityId, Long registrationId, String reason);

    /** 管理员/当前活动负责人代确认待确认报名（仅 status=2），复用学生确认全部校验 */
    void confirmByManager(Long activityId, Long registrationId);

    /** 管理员/当前活动负责人代取消待确认报名（仅 status=2） */
    void cancelPendingByManager(Long activityId, Long registrationId, String reason);

    /** 查询当前学生的报名状态 */
    MyRegistrationVO getMy(Long activityId);

    /** 报名前时间冲突预检（当前学生，返回全部冲突项，不抛异常） */
    ConflictCheckVO checkConflict(Long activityId);

    /** 报名名单分页查询（管理员/活动负责人） */
    PageResult<RegistrationVO> page(RegistrationQuery query);

    /** 报名名单统计：有效 / 待确认 / 已取消（管理员/活动负责人） */
    RegistrationStatsVO stats(Long activityId);

    /** 导出报名名单（管理员/活动负责人，查询条件与分页列表一致） */
    List<RegistrationVO> listForExport(RegistrationQuery query);

    // ---------- 以下为可复用的公共业务能力（推荐等其他模块复用，避免复制报名规则） ----------

    /**
     * 当前登录用户对应的学生档案（含专业/年级/班级）。
     * 身份取自 JWT，学生ID 不接受前端传入。
     */
    StudentVO getCurrentStudent();

    /**
     * 报名阻塞原因（报名时间窗 + 专业/年级/班级/技能资格），与 {@link #register(Long)} 判断口径一致。
     * 全部满足时返回空集合，不抛异常。
     */
    List<String> findRegistrationBlockers(Activity activity, StudentVO student);

    /**
     * 时间冲突明细（课表课程 + 已报名活动，与 {@link #checkConflict(Long)} 同一套算法）。
     *
     * <p>无课表时返回空集合（无法判定课程冲突，由调用方以 hasSchedule 区分）；
     * 学生有课表且活动覆盖日期落在已配置学期之外时抛业务异常 —— 表示「无法判定」，不是「无冲突」。</p>
     */
    List<ConflictVO> findTimeConflicts(Activity activity, Long studentId);

    /**
     * 指定学生对活动当前报名条件的未满足原因（空集合=满足）。
     * 供关键信息变更后复核已报名学生资格复用，口径与报名完全一致。
     */
    List<String> findQualificationFailures(Long activityId, StudentVO student);
}

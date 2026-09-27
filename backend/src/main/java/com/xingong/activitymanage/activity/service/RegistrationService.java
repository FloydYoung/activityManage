package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.vo.StudentVO;

import java.util.List;

/**
 * 活动报名服务
 */
public interface RegistrationService {

    /** 学生报名 */
    void register(Long activityId);

    /** 取消报名 */
    void cancel(Long activityId);

    /** 查询当前学生的报名状态 */
    MyRegistrationVO getMy(Long activityId);

    /** 报名前时间冲突预检（当前学生，返回全部冲突项，不抛异常） */
    ConflictCheckVO checkConflict(Long activityId);

    /** 报名名单分页查询（管理员/活动负责人） */
    PageResult<RegistrationVO> page(RegistrationQuery query);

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

    /** 时间冲突明细（课表课程 + 已报名活动，与 {@link #checkConflict(Long)} 同一套算法），不抛异常 */
    List<ConflictVO> findTimeConflicts(Activity activity, Long studentId);
}

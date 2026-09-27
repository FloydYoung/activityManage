package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityAudit;
import com.xingong.activitymanage.activity.vo.ActivityAuditVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 活动 Mapper（含报名条件、审核记录）
 */
@Mapper
public interface ActivityMapper {

    // ---------- 活动基础 ----------
    int insert(Activity activity);

    /** 全量修改（草稿态） */
    int update(Activity activity);

    /** 局部修改（仅简介与地点，已发布/进行中态） */
    int updatePartial(Activity activity);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    int updateCancel(@Param("id") Long id, @Param("status") Integer status,
                     @Param("cancelReason") String cancelReason);

    // ---------- 状态机自动流转（定时任务） ----------

    /** 已发布(2) 且已到开始时间、未到结束时间 → 进行中(3) */
    int autoStartInProgress(@Param("now") LocalDateTime now);

    /** 已发布(2)/进行中(3) 且已过结束时间 → 已结束(4)（含服务停机期间错过「进行中」的活动） */
    int autoEndExpired(@Param("now") LocalDateTime now);

    int deleteById(Long id);

    Activity selectById(Long id);

    /** 锁定活动行（FOR UPDATE），用于并发报名人数保护（当前读 + 行 X 锁持有到事务结束） */
    Activity selectByIdForUpdate(Long id);

    ActivityVO selectActivityVOById(Long id);

    List<ActivityVO> selectActivityList(ActivityQuery query);

    long countActivity(ActivityQuery query);

    // ---------- 报名条件查询 ----------
    List<Long> selectMajorConditionIds(Long activityId);

    List<Long> selectGradeConditionIds(Long activityId);

    List<Long> selectClassConditionIds(Long activityId);

    List<Long> selectSkillConditionIds(Long activityId);

    // ---------- 报名条件名称查询（供详情页展示，避免前端调用 ADMIN 专属字典接口） ----------
    List<String> selectMajorConditionNames(Long activityId);

    List<String> selectGradeConditionNames(Long activityId);

    List<String> selectClassConditionNames(Long activityId);

    List<String> selectSkillConditionNames(Long activityId);

    // ---------- 报名条件写入 ----------
    int insertMajorConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertGradeConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertClassConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertSkillConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int deleteMajorConditions(Long activityId);

    int deleteGradeConditions(Long activityId);

    int deleteClassConditions(Long activityId);

    int deleteSkillConditions(Long activityId);

    // ---------- 条件 ID 校验 ----------
    long countMajors(@Param("ids") List<Long> ids);

    long countGrades(@Param("ids") List<Long> ids);

    long countClasses(@Param("ids") List<Long> ids);

    long countSkillTags(@Param("ids") List<Long> ids);

    // ---------- 审核记录 ----------
    int insertAudit(ActivityAudit audit);

    List<ActivityAuditVO> selectAuditsByActivityId(Long activityId);

    int deleteAuditsByActivityId(Long activityId);

    // ---------- 已报名活动冲突检测 ----------

    /** 查询学生有效报名（status=1）的其他活动（排除当前活动） */
    List<Activity> selectRegisteredByStudent(@Param("studentId") Long studentId,
                                             @Param("excludeActivityId") Long excludeActivityId);
}

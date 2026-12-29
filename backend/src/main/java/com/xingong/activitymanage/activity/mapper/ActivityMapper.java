package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityAudit;
import com.xingong.activitymanage.activity.entity.ActivityChangeLog;
import com.xingong.activitymanage.activity.vo.ActivityAuditVO;
import com.xingong.activitymanage.activity.vo.ActivityChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityStatsVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 活动 Mapper（含报名条件、审核记录）
 */
@Mapper
public interface ActivityMapper {
    record TargetLabel(Long activityId,String scopeType,String name) {}
    record Participation(long expected,long automatic,long registered) {}
    List<TargetLabel> targetLabels(@org.apache.ibatis.annotations.Param("ids") List<Long> ids);
    Participation participation(@org.apache.ibatis.annotations.Param("id") Long id);


    // ---------- 活动基础 ----------
    int insert(Activity activity);

    /** 全量修改（草稿态） */
    int update(Activity activity);

    /** 局部修改（仅简介，已发布/进行中态；地点等关键信息必须走变更流程） */
    int updatePartial(Activity activity);

    /** 关键信息变更：单独更新地点 */
    int updateLocation(@Param("id") Long id, @Param("location") String location);

    /** 关键信息变更：单独更新人数上限 */
    int updateMaxParticipants(@Param("id") Long id, @Param("maxParticipants") Integer maxParticipants);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    int updateCancel(@Param("id") Long id, @Param("status") Integer status,
                     @Param("cancelReason") String cancelReason);

    /** 延期 / 关键信息变更：更新时间相关字段 */
    int updateTimes(@Param("id") Long id,
                    @Param("startTime") LocalDateTime startTime,
                    @Param("endTime") LocalDateTime endTime,
                    @Param("signupStartTime") LocalDateTime signupStartTime,
                    @Param("signupEndTime") LocalDateTime signupEndTime);

    /** 归档：状态置为已归档并记录归档时间 */
    int updateArchive(@Param("id") Long id, @Param("status") Integer status,
                      @Param("archiveTime") LocalDateTime archiveTime);

    /** 设置/移除活动海报（posterFileId 为空即移除） */
    int updatePoster(@Param("id") Long id, @Param("posterFileId") Long posterFileId);

    /** 海报文件当前被哪个活动引用；未被引用返回 null */
    Long selectActivityIdByPosterFileId(Long fileId);

    /** 按当前用户可见范围统计各状态活动数 */
    ActivityStatsVO selectStats(ActivityQuery query);

    // ---------- 负责人管理 ----------

    /** 启用且具有 ACTIVITY_OWNER 角色的可选负责人 */
    List<ActivityOwnerCandidateVO> selectOwnerCandidates(@Param("keyword") String keyword,
                                                         @Param("limit") int limit);

    /** 管理员变更活动负责人（当前系统负责人即 creator_id） */
    int updateCreatorId(@Param("id") Long id, @Param("creatorId") Long creatorId);

    /** 该活动已有多少条负责人变更记录，用于区分首次指派/后续转交 */
    int countOwnerChangeLogs(@Param("activityId") Long activityId);

    /** 负责人变更历史（按时间倒序） */
    List<ActivityOwnerChangeVO> selectOwnerChangeLogs(@Param("activityId") Long activityId);

    // ---------- 变更历史 ----------
    int insertChangeLog(ActivityChangeLog log);

    @org.apache.ibatis.annotations.Select("SELECT stage FROM activity_execution_record WHERE activity_id=#{id} ORDER BY revision DESC LIMIT 1")
    String executionStage(@Param("id") Long id);

    @org.apache.ibatis.annotations.Select("""
        <script>
        SELECT a.id, CASE WHEN h.organization_id IS NULL THEN 'NO_HOST'
          ELSE COALESCE((SELECT r.stage FROM activity_execution_record r
            WHERE r.activity_id=a.id ORDER BY r.revision DESC LIMIT 1),'OPEN') END AS owner_stage
        FROM activity a LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        WHERE a.id IN <foreach collection="ids" item="key" open="(" close=")" separator=",">#{key}</foreach>
        </script>
        """)
    List<ActivityVO> ownerStages(@Param("ids") List<Long> ids);

    @org.apache.ibatis.annotations.Select("""
        SELECT EXISTS(SELECT 1 FROM activity_application p JOIN activity_change_log l ON l.activity_id=p.activity_id
          WHERE p.activity_id=#{id} AND p.application_status='APPROVED' AND p.admin_revision IS NOT NULL
          AND l.change_type='APPLICATION_GENERATED')
        """)
    boolean approvedSource(@Param("id") Long id);

    List<ActivityChangeVO> selectChangeLogsByActivityId(Long activityId);

    int deleteChangeLogsByActivityId(Long activityId);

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

    /** 导出：与列表相同的筛选条件，不分页 */
    List<ActivityVO> selectActivityListForExport(ActivityQuery query);

    long countActivity(ActivityQuery query);

    // ---------- 报名条件查询 ----------
    List<Long> selectSkillConditionIds(Long activityId);

    // ---------- 报名条件名称查询（供详情页展示，避免前端调用 ADMIN 专属字典接口） ----------
    List<String> selectMajorConditionNames(Long activityId);

    List<String> selectGradeConditionNames(Long activityId);

    List<String> selectClassConditionNames(Long activityId);

    List<String> selectSkillConditionNames(Long activityId);

    /** 已有技能条件标签明细（含 status/sort），供条件编辑页回填停用标签 */
    List<TagVO> selectSkillConditionTags(Long activityId);

    // ---------- 活动兴趣标签（独立于技能条件） ----------
    List<Long> selectInterestTagIds(Long activityId);

    List<TagVO> selectInterestTags(Long activityId);

    // ---------- 报名条件写入 ----------
    int insertMajorConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertGradeConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertClassConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int insertSkillConditions(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int clearRequirements(Long activityId);

    record Requirement(String requirementType, Long targetKey) {}
    List<Requirement> requirements(Long activityId);

    default java.util.Map<String,List<Long>> requirementsByType(Long activityId) {
        return requirements(activityId).stream().collect(java.util.stream.Collectors.groupingBy(
                Requirement::requirementType, java.util.stream.Collectors.mapping(
                        Requirement::targetKey, java.util.stream.Collectors.toList())));
    }

    int deleteMajorConditions(Long activityId);

    int deleteGradeConditions(Long activityId);

    int deleteClassConditions(Long activityId);

    int deleteSkillConditions(Long activityId);

    int insertInterestTags(@Param("activityId") Long activityId, @Param("ids") List<Long> ids);

    int deleteInterestTags(Long activityId);

    // ---------- 条件 ID 校验 ----------
    long countMajors(@Param("ids") List<Long> ids);

    long countGrades(@Param("ids") List<Long> ids);

    long countClasses(@Param("ids") List<Long> ids);

    long countSkillTags(@Param("ids") List<Long> ids);

    /** 给定ID中「启用且 tag_type=2」的标签数量（新增条件必须为启用标签） */
    long countEnabledSkillTags(@Param("ids") List<Long> ids);

    /** 给定ID中 tag_type=1 的标签数量 */
    long countInterestTags(@Param("ids") List<Long> ids);

    /** 给定ID中「审核通过且启用」的兴趣标签数量 */
    long countPublicInterestTags(@Param("ids") List<Long> ids);

    // ---------- 审核记录 ----------
    int insertAudit(ActivityAudit audit);

    List<ActivityAuditVO> selectAuditsByActivityId(Long activityId);

    int deleteAuditsByActivityId(Long activityId);

    // ---------- 已报名活动冲突检测 ----------

    /** 查询学生有效报名（status=1）的其他活动（排除当前活动） */
    List<Activity> selectRegisteredByStudent(@Param("studentId") Long studentId,
                                             @Param("excludeActivityId") Long excludeActivityId);
}

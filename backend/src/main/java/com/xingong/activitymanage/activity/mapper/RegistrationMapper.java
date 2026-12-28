package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.vo.AffectedRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationStatsVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动报名 Mapper
 */
@Mapper
public interface RegistrationMapper {
    boolean invalidTargets(@Param("id") Long id);
    List<Long> lockCandidates(@Param("id") Long id,@Param("after") long after);
    List<Long> eligibleBatch(@Param("id") Long id,@Param("ids") List<Long> ids);
    int insertForced(@Param("id") Long id,@Param("ids") List<Long> ids,@Param("status") int status);
    List<Long> myForced(@Param("user") Long user,@Param("ids") List<Long> ids);


    /** 根据活动与学生查询报名记录（唯一约束 activity_id + student_id） */
    Registration selectByActivityAndStudent(@Param("activityId") Long activityId, @Param("studentId") Long studentId);

    /** 根据主键查询报名记录（代签到时校验报名归属与状态） */
    Registration selectById(@Param("id") Long id);

    int insert(Registration registration);

    /** 恢复报名：status →1，清空取消信息，更新报名时间 */
    int restore(@Param("id") Long id);

    /** 取消报名：status →0，写入取消时间与取消原因 */
    int cancel(@Param("id") Long id, @Param("cancelReason") String cancelReason);

    /** 管理员/负责人代取消：仅当 status=1 时更新，返回影响行数用于状态并发校验 */
    int cancelValidById(@Param("id") Long id, @Param("cancelReason") String cancelReason);

    /** 管理员/负责人代确认：仅当 status=2 时更新为 1 */
    int confirmPendingById(@Param("id") Long id);

    /** 管理员/负责人代取消待确认：仅当 status=2 时更新为 0 */
    int cancelPendingById(@Param("id") Long id, @Param("cancelReason") String cancelReason);

    /** 活动延期后转为待确认：status 1→2 */
    int markPendingConfirm(@Param("id") Long id);

    /** 学生确认继续参加：status 2→1，写入确认时间，清空取消信息 */
    int confirm(@Param("id") Long id);

    /** 延期后课程冲突自动取消：status →0，记录自动取消原因 */
    int autoCancel(@Param("id") Long id, @Param("cancelReason") String cancelReason);

    /**
     * 活动取消/归档时批量取消该活动下仍处于待确认状态的报名。
     * 只更新 status=2 的记录，保留原报名行；status=1 的有效报名不受影响。
     */
    int autoCancelPendingByActivity(@Param("activityId") Long activityId,
                                    @Param("cancelReason") String cancelReason);

    /** 查询活动的受影响报名（含学生专业/年级/班级与用户ID） */
    List<AffectedRegistrationVO> selectAffectedRegistrations(@Param("activityId") Long activityId,
                                                             @Param("status") Integer status);

    List<RegistrationVO> selectRegistrationList(@Param("query") RegistrationQuery query);

    /** 导出名单：与分页查询同源，按批次读取并补充活动名称 */
    List<RegistrationVO> selectRegistrationListForExport(@Param("query") RegistrationQuery query,
                                                         @Param("offset") int offset,
                                                         @Param("pageSize") int pageSize);

    long countRegistration(@Param("query") RegistrationQuery query);

    /** 查询学生拥有的技能标签ID（tag_type=2） */
    List<Long> selectStudentSkillTagIds(@Param("studentId") Long studentId);

    /** 统计活动有效报名人数（status=1） */
    long countValidRegistration(@Param("activityId") Long activityId);

    /** 按状态统计活动报名名单 */
    RegistrationStatsVO countByStatus(@Param("activityId") Long activityId);
}

package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动报名 Mapper
 */
@Mapper
public interface RegistrationMapper {

    /** 根据活动与学生查询报名记录（唯一约束 activity_id + student_id） */
    Registration selectByActivityAndStudent(@Param("activityId") Long activityId, @Param("studentId") Long studentId);

    /** 根据主键查询报名记录（代签到时校验报名归属与状态） */
    Registration selectById(@Param("id") Long id);

    int insert(Registration registration);

    /** 恢复报名：status 0→1，清空 cancel_time，更新报名时间 */
    int restore(@Param("id") Long id);

    /** 取消报名：status 1→0，写入 cancel_time */
    int cancel(@Param("id") Long id);

    List<RegistrationVO> selectRegistrationList(RegistrationQuery query);

    long countRegistration(RegistrationQuery query);

    /** 查询学生拥有的技能标签ID（tag_type=2） */
    List<Long> selectStudentSkillTagIds(@Param("studentId") Long studentId);

    /** 统计活动有效报名人数（status=1） */
    long countValidRegistration(@Param("activityId") Long activityId);
}

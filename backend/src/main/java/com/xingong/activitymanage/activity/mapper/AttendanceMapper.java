package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.entity.Attendance;
import com.xingong.activitymanage.activity.vo.AttendanceCandidateVO;
import com.xingong.activitymanage.activity.vo.AttendanceVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 活动签到 Mapper
 */
@Mapper
public interface AttendanceMapper {

    /** 根据报名记录查询签到（一次报名仅一条签到） */
    Attendance selectByRegistrationId(Long registrationId);

    int insert(Attendance attendance);

    List<AttendanceVO> selectAttendanceList(@Param("activityId") Long activityId,
                                            @Param("offset") int offset,
                                            @Param("pageSize") int pageSize);

    /** 统计活动已签到人数 */
    long countAttendance(Long activityId);

    /** 代签到候选：活动有效报名学生 + 其签到状态（keyword 按学号/姓名模糊匹配） */
    List<AttendanceCandidateVO> selectCandidates(@Param("activityId") Long activityId,
                                                 @Param("keyword") String keyword);
}

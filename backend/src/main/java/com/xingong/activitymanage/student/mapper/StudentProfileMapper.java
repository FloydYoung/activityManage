package com.xingong.activitymanage.student.mapper;

import com.xingong.activitymanage.student.vo.ActivityTypeCountVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 学生画像聚合查询 Mapper（全部为实时聚合，不落库、不新建画像表）
 */
@Mapper
public interface StudentProfileMapper {

    /** 有效报名（status=1）的活动数量 */
    int countRegistered(@Param("studentId") Long studentId);

    /** 已结束（status=4）活动的数量 */
    int countCompleted(@Param("studentId") Long studentId);

    /** 已签到活动数量 */
    int countCheckedIn(@Param("studentId") Long studentId);

    /** 已结束活动的类型分布 */
    List<ActivityTypeCountVO> selectTypeDistribution(@Param("studentId") Long studentId);

    /** 已评价数量 */
    int countEvaluation(@Param("studentId") Long studentId);

    /** 平均评分（无评价返回 null） */
    Double selectAverageRating(@Param("studentId") Long studentId);

    /** 课表课程数量（>0 视为已导入课表） */
    int countScheduleCourse(@Param("studentId") Long studentId);
}

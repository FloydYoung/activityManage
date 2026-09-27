package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 学生历史活动记录 Mapper
 */
@Mapper
public interface StudentActivityMapper {

    List<StudentActivityVO> selectStudentActivityList(StudentActivityQuery query);

    long countStudentActivity(StudentActivityQuery query);
}

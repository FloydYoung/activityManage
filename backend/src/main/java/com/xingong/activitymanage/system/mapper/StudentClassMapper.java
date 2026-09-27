package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.StudentClass;
import com.xingong.activitymanage.system.vo.ClassVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 班级 Mapper
 */
@Mapper
public interface StudentClassMapper {

    /** 查询班级列表（gradeId 为空查全部） */
    List<ClassVO> selectClassList(Long gradeId);

    StudentClass selectById(Long id);

    ClassVO selectClassById(Long id);

    int insert(StudentClass studentClass);

    int update(StudentClass studentClass);

    int deleteById(Long id);

    List<String> checkRefs(Long id);
}

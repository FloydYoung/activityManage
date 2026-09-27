package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.entity.Student;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 学生 Mapper
 */
@Mapper
public interface StudentMapper {

    List<StudentVO> selectStudentList(StudentQuery query);

    long countStudent(StudentQuery query);

    StudentVO selectStudentById(Long id);

    /** 根据关联用户ID查询学生（用于用户与学生关联查询） */
    StudentVO selectByUserId(Long userId);

    Student selectById(Long id);

    int insert(Student student);

    int update(Student student);

    int deleteById(Long id);

    int countByStudentNo(@Param("studentNo") String studentNo, @Param("excludeId") Long excludeId);

    List<String> checkRefs(Long id);
}

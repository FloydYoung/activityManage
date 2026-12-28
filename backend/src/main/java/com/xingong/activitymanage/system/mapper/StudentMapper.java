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

    /** 根据学号查询学生（用于批量导入冲突检查） */
    StudentVO selectByStudentNo(@Param("studentNo") String studentNo);

    /** 判断用户是否已有关联学生档案（用于账号停用与一致性检查） */
    int countByUserId(@Param("userId") Long userId);

    /** 一致性检查：有 STUDENT 角色但无学生档案 */
    List<com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO> selectStudentRoleWithoutStudent();

    /** 一致性检查：学生档案关联用户不存在（外键已阻止，保留防御性检查） */
    List<com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO> selectStudentsWithoutUser();

    /** 一致性检查：学生档案关联账号缺少 STUDENT 角色 */
    List<com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO> selectStudentsWithoutStudentRole();

    /** 一致性检查：登录账号与学号不一致 */
    List<com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO> selectUsernameMismatch();

    /** 一致性检查：学号重复（唯一索引已阻止，保留防御性检查） */
    List<com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO> selectDuplicateStudentNo();

    Student selectById(Long id);

    /**
     * 锁定学生行（当前读），用于串行化同一学生的跨活动报名/确认/取消，
     * 避免两个不同活动同时通过「已报名活动冲突」检查后都落库。
     */
    Long selectIdByUserIdForUpdate(@Param("userId") Long userId);

    /** 按学生ID锁定学生行（管理端代确认时与学生自助确认保持同一锁顺序） */
    Long selectIdByIdForUpdate(@Param("id") Long id);

    int insert(Student student);

    int update(Student student);

    int deleteById(Long id);

    int countByStudentNo(@Param("studentNo") String studentNo, @Param("excludeId") Long excludeId);

    List<String> checkRefs(Long id);
}

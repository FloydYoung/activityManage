package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.Grade;
import com.xingong.activitymanage.system.vo.GradeVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 年级 Mapper
 */
@Mapper
public interface GradeMapper {

    /** 查询年级列表（majorId 为空查全部） */
    List<GradeVO> selectGradeList(Long majorId);

    Grade selectById(Long id);

    GradeVO selectGradeById(Long id);

    int insert(Grade grade);

    int update(Grade grade);

    int deleteById(Long id);

    List<String> checkRefs(Long id);
}

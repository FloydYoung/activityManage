package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.dto.ClassDTO;
import com.xingong.activitymanage.system.vo.ClassVO;

import java.util.List;

/**
 * 班级服务
 */
public interface ClassService {

    List<ClassVO> list(Long gradeId);

    ClassVO getById(Long id);

    Long add(ClassDTO dto);

    void update(Long id, ClassDTO dto);

    void delete(Long id);
}

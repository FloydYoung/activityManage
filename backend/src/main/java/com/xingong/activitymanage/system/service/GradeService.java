package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.dto.GradeDTO;
import com.xingong.activitymanage.system.vo.GradeVO;

import java.util.List;

/**
 * 年级服务
 */
public interface GradeService {

    List<GradeVO> list(Long majorId);

    GradeVO getById(Long id);

    Long add(GradeDTO dto);

    void update(Long id, GradeDTO dto);

    void delete(Long id);
}

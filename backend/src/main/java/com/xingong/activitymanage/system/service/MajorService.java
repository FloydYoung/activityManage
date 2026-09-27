package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.dto.MajorDTO;
import com.xingong.activitymanage.system.vo.MajorVO;

import java.util.List;

/**
 * 专业服务
 */
public interface MajorService {

    List<MajorVO> list();

    MajorVO getById(Long id);

    Long add(MajorDTO dto);

    void update(Long id, MajorDTO dto);

    void delete(Long id);
}

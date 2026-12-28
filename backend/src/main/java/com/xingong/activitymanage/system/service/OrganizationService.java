package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.dto.OrganizationDTO;
import com.xingong.activitymanage.system.vo.OrganizationVO;
import java.util.List;

public interface OrganizationService {
    List<OrganizationVO> tree();
    OrganizationVO detail(Long id);
    Long add(OrganizationDTO dto);
    void update(Long id, OrganizationDTO dto);
    void changeStatus(Long id, int status);
    void delete(Long id);
}

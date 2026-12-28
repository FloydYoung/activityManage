package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.Organization;
import com.xingong.activitymanage.system.vo.OrganizationVO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface OrganizationMapper {
    List<OrganizationVO> list();
    OrganizationVO detail(Long id);
    List<Organization> lockTree();
    Organization lockForMajor(Long id);
    boolean hasActiveMembers(Long id);
    boolean hasMajors(Long id);
    void insert(Organization org);
    void update(Organization org);
    void delete(Long id);
}

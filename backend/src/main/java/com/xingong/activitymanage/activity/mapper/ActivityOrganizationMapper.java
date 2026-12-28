package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ActivityOrganizationMapper {
    record Link(Long activityId, Long organizationId, String orgName, String organizationRole) {}
    record Option(Long id, String orgName, String orgCode, String orgType) {}

    List<Link> links(@Param("ids") Collection<Long> ids);
    List<Option> enabled();
    List<Option> lockEnabled(@Param("ids") Collection<Long> ids);
    void insert(@Param("activityId") Long activityId, @Param("host") Long host,
                @Param("undertaking") Collection<Long> undertaking);
    void remove(Long activityId);
    List<Long> lockOwnerGrants(@Param("ownerId") Long ownerId, @Param("ids") Collection<Long> ids);
    List<ActivityOwnerCandidateVO> candidates(@Param("ids") Collection<Long> ids, @Param("keyword") String keyword);
}

package com.xingong.activitymanage.activity.mapper;

import com.xingong.activitymanage.activity.dto.TagAdminQuery;
import com.xingong.activitymanage.activity.entity.Tag;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 标签管理 Mapper（分页、CRUD、引用统计）
 */
@Mapper
public interface TagAdminMapper {

    List<TagAdminVO> selectTagPage(TagAdminQuery query);

    long countTag(TagAdminQuery query);

    Tag selectById(Long id);

    /** 某类型的全部标签（含待审核/驳回/停用），用于自定义标签查重 */
    List<Tag> selectAllByType(@Param("tagType") Integer tagType);

    /** 同类型下重名校验；excludeId 非空时排除自身（修改场景） */
    long countByNameAndType(@Param("tagName") String tagName,
                            @Param("tagType") Integer tagType,
                            @Param("excludeId") Long excludeId);

    int insert(Tag tag);

    int update(Tag tag);

    int deleteById(Long id);

    /** 审核学生自定义标签：同步更新 review_status 与是否启用 */
    int updateReviewStatus(@Param("id") Long id,
                           @Param("reviewStatus") Integer reviewStatus,
                           @Param("status") Integer status);

    long countStudentRefs(Long id);

    long countActivityRefs(Long id);

    /** 活动兴趣标签引用数（activity_interest_tag） */
    long countActivityInterestRefs(Long id);
}

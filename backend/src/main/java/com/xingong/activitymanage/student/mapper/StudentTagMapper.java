package com.xingong.activitymanage.student.mapper;

import com.xingong.activitymanage.activity.vo.TagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 学生标签 Mapper（student_tag 关联表读写；表结构不变）
 */
@Mapper
public interface StudentTagMapper {

    /** 学生拥有的标签（tagType 为空查全部） */
    List<TagVO> selectTagsByStudentId(@Param("studentId") Long studentId, @Param("tagType") Integer tagType);

    /** 学生已关联的标签ID（tagType 为空查全部） */
    List<Long> selectTagIdsByStudentId(@Param("studentId") Long studentId, @Param("tagType") Integer tagType);

    /** 从给定ID中筛出「确实存在且 tag_type 匹配」的标签ID，用于写入前校验 */
    List<Long> selectValidTagIds(@Param("ids") List<Long> ids, @Param("tagType") Integer tagType);

    /** 从给定ID中筛出「启用且 tag_type 匹配」的标签ID（新增标签必须为启用状态） */
    List<Long> selectEnabledTagIds(@Param("ids") List<Long> ids, @Param("tagType") Integer tagType);

    /** 删除学生某类型的标签关系（依赖 tag.tag_type 区分，关系表本身无类型列） */
    int deleteByStudentIdAndTagType(@Param("studentId") Long studentId, @Param("tagType") Integer tagType);

    /** 批量建立标签关系（入参已去重） */
    int insertBatch(@Param("studentId") Long studentId, @Param("tagIds") List<Long> tagIds);

    /** 是否已建立某个标签关联 */
    long countAssociation(@Param("studentId") Long studentId, @Param("tagId") Long tagId);

    /** 建立单个标签关联；已存在时忽略（自定义标签保存使用） */
    int insertAssociationIgnore(@Param("studentId") Long studentId, @Param("tagId") Long tagId);

    /** 查询指定标签ID的名称（用于推荐理由文案） */
    List<TagVO> selectTagsByIds(@Param("ids") List<Long> ids);
}

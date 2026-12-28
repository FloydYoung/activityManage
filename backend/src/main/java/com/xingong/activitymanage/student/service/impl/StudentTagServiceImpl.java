package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.mapper.StudentTagMapper;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.StudentTagVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 学生标签服务实现。
 *
 * <p>学生身份统一由 {@link RegistrationService#getCurrentStudent()} 从 JWT 解析，
 * 请求体里只允许出现「标签ID」，不接收 studentId。</p>
 */
@Service
public class StudentTagServiceImpl implements StudentTagService {

    private final StudentTagMapper studentTagMapper;
    private final RegistrationService registrationService;

    public StudentTagServiceImpl(StudentTagMapper studentTagMapper, RegistrationService registrationService) {
        this.studentTagMapper = studentTagMapper;
        this.registrationService = registrationService;
    }

    @Override
    public StudentTagVO getMyTags() {
        Long studentId = currentStudentId();
        StudentTagVO vo = new StudentTagVO();
        vo.setInterestTags(emptyIfNull(listTagsOf(studentId, TagType.INTEREST)));
        vo.setSkillTags(emptyIfNull(listTagsOf(studentId, TagType.SKILL)));
        return vo;
    }

    @Override
    @Transactional
    public void updateMyTags(StudentTagUpdateDTO dto) {
        Long studentId = currentStudentId();
        // 两类标签分别校验类型；任一类不合法则整个事务回滚，不会出现只更新一半的情况
        List<Long> interestIds = validateAndDedup(studentId, dto == null ? null : dto.getInterestTagIds(),
                TagType.INTEREST, "兴趣标签");
        List<Long> skillIds = validateAndDedup(studentId, dto == null ? null : dto.getSkillTagIds(),
                TagType.SKILL, "技能标签");

        replace(studentId, TagType.INTEREST, interestIds);
        replace(studentId, TagType.SKILL, skillIds);
    }

    @Override
    public List<TagVO> listTagsOf(Long studentId, Integer tagType) {
        if (studentId == null) {
            return Collections.emptyList();
        }
        return emptyIfNull(studentTagMapper.selectTagsByStudentId(studentId, tagType));
    }

    // ---------- 内部 ----------

    private Long currentStudentId() {
        StudentVO student = registrationService.getCurrentStudent();
        return student.getId();
    }

    /** 覆盖式替换某一类标签：先按类型删除旧关系，再插入新关系 */
    private void replace(Long studentId, int tagType, List<Long> tagIds) {
        studentTagMapper.deleteByStudentIdAndTagType(studentId, tagType);
        if (!tagIds.isEmpty()) {
            studentTagMapper.insertBatch(studentId, tagIds);
        }
    }

    /**
     * 校验标签ID并去重：必须全部存在且 tag_type 与所属分组一致。
     * 这样兴趣标签不可能被写进技能关系，反之亦然。
     * 已关联的停用标签允许保留；新增的标签必须是启用状态。
     */
    private List<Long> validateAndDedup(Long studentId, List<Long> tagIds, int tagType, String label) {
        if (tagIds == null || tagIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        for (Long id : tagIds) {
            if (id == null) {
                throw new BusinessException(label + "ID不能为空");
            }
            distinct.add(id);
        }
        List<Long> ids = new ArrayList<>(distinct);
        List<Long> valid = studentTagMapper.selectValidTagIds(ids, tagType);
        if (valid == null || valid.size() != ids.size()) {
            throw new BusinessException("存在无效的" + label + "（标签不存在或类型不匹配）");
        }
        List<Long> existing = studentTagMapper.selectTagIdsByStudentId(studentId, tagType);
        LinkedHashSet<Long> existingSet = new LinkedHashSet<>(existing == null ? Collections.emptyList() : existing);
        List<Long> added = ids.stream().filter(id -> !existingSet.contains(id)).toList();
        if (!added.isEmpty()) {
            List<Long> enabled = studentTagMapper.selectEnabledTagIds(added, tagType);
            if (enabled == null || enabled.size() != added.size()) {
                throw new BusinessException("存在已停用的" + label + "，不能新增选择");
            }
        }
        // 关系表主键为 (student_id, tag_id)，去重后不可能触发重复写入
        return ids;
    }

    private List<TagVO> emptyIfNull(List<TagVO> list) {
        return list == null ? Collections.emptyList() : list;
    }
}

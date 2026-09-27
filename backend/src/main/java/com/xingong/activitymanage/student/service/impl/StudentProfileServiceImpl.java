package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.student.mapper.StudentProfileMapper;
import com.xingong.activitymanage.student.service.StudentProfileService;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.ActivityTypeCountVO;
import com.xingong.activitymanage.student.vo.StudentProfileVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * 学生画像服务实现。
 *
 * <p>全部字段实时聚合自 student / student_class / grade / major / student_tag / registration /
 * attendance / evaluation / schedule_course，不新增画像表、不保存冗余画像数据。</p>
 */
@Service
public class StudentProfileServiceImpl implements StudentProfileService {

    private final StudentProfileMapper studentProfileMapper;
    private final StudentTagService studentTagService;
    private final RegistrationService registrationService;

    public StudentProfileServiceImpl(StudentProfileMapper studentProfileMapper,
                                     StudentTagService studentTagService,
                                     RegistrationService registrationService) {
        this.studentProfileMapper = studentProfileMapper;
        this.studentTagService = studentTagService;
        this.registrationService = registrationService;
    }

    @Override
    public StudentProfileVO getMyProfile() {
        // 身份来自 JWT；画像只能查本人，接口不接收 studentId
        StudentVO student = registrationService.getCurrentStudent();
        Long studentId = student.getId();

        StudentProfileVO vo = new StudentProfileVO();
        // 1. 基础信息（专业/年级由 student → student_class → grade → major 派生）
        vo.setStudentNo(student.getStudentNo());
        vo.setStudentName(student.getRealName());
        vo.setMajorName(student.getMajorName());
        vo.setGradeName(student.getGradeName());
        vo.setClassName(student.getClassName());
        // 2. 兴趣标签 / 3. 技能标签（无标签返回空数组）
        vo.setInterestTags(emptyIfNull(studentTagService.listTagsOf(studentId, TagType.INTEREST)));
        vo.setSkillTags(emptyIfNull(studentTagService.listTagsOf(studentId, TagType.SKILL)));
        // 4. 历史参与统计
        vo.setRegisteredCount(studentProfileMapper.countRegistered(studentId));
        vo.setCompletedCount(studentProfileMapper.countCompleted(studentId));
        vo.setCheckedInCount(studentProfileMapper.countCheckedIn(studentId));
        List<ActivityTypeCountVO> distribution = studentProfileMapper.selectTypeDistribution(studentId);
        vo.setTypeDistribution(emptyIfNull(distribution));
        // 5. 评价信息（无评价时数量 0、均分 0，不返回 null）
        vo.setEvaluationCount(studentProfileMapper.countEvaluation(studentId));
        Double average = studentProfileMapper.selectAverageRating(studentId);
        vo.setAverageRating(average == null ? 0D : round1(average));
        // 6. 课表状态
        vo.setHasSchedule(studentProfileMapper.countScheduleCourse(studentId) > 0);
        return vo;
    }

    /** 平均分保留一位小数，避免前端展示一长串浮点尾数 */
    private double round1(double value) {
        return Math.round(value * 10D) / 10D;
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }
}

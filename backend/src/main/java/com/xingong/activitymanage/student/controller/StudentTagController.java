package com.xingong.activitymanage.student.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.StudentTagVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生标签接口（学生自助维护本人的兴趣/技能标签）。
 *
 * <p>路径固定为 /my：学生身份取自 JWT，接口不接收 studentId，无法编辑他人标签。</p>
 */
@RestController
@RequestMapping("/api/student/tag")
public class StudentTagController {

    private final StudentTagService studentTagService;

    public StudentTagController(StudentTagService studentTagService) {
        this.studentTagService = studentTagService;
    }

    /** 查询本人标签（兴趣 + 技能） */
    @GetMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<StudentTagVO> getMyTags() {
        return Result.success(studentTagService.getMyTags());
    }

    /** 覆盖式更新本人标签（兴趣与技能分别校验 tag_type） */
    @PutMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> updateMyTags(@RequestBody StudentTagUpdateDTO dto) {
        studentTagService.updateMyTags(dto);
        return Result.success();
    }
}

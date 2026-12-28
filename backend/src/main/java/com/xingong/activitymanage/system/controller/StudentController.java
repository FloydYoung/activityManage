package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.dto.StudentUpdateDTO;
import com.xingong.activitymanage.system.service.StudentArchiveService;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.vo.StudentArchiveVO;
import com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO;
import com.xingong.activitymanage.system.vo.StudentVO;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生管理接口
 */
@RestController
@RequestMapping("/api/system/student")
public class StudentController {

    private final StudentService studentService;
    private final StudentArchiveService studentArchiveService;

    public StudentController(StudentService studentService,
                             StudentArchiveService studentArchiveService) {
        this.studentService = studentService;
        this.studentArchiveService = studentArchiveService;
    }

    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<StudentVO>> page(StudentQuery query) {
        return Result.success(studentService.page(query));
    }

    /** 学生账号/学籍一致性检查（只读，不自动修复） */
    @GetMapping("/consistency-check")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<StudentConsistencyIssueVO>> consistencyCheck() {
        return Result.success(studentService.checkConsistency());
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentVO> getById(@PathVariable Long id) {
        return Result.success(studentService.getById(id));
    }

    /** 学生综合档案：基本信息/账号/标签/课表/成长画像 + 活动/评价第一页（管理员只读） */
    @GetMapping("/{id}/profile")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentArchiveVO> profile(@PathVariable Long id,
                                            @RequestParam(required = false) Integer year) {
        return Result.success(studentArchiveService.getProfile(id, year));
    }

    /** 学生活动参与记录分页（管理员只读） */
    @GetMapping("/{id}/activities")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<StudentActivityVO>> pageActivities(@PathVariable Long id,
                                                                StudentActivityQuery query) {
        return Result.success(studentArchiveService.pageActivities(id, query));
    }

    /** 学生评价记录分页（管理员只读） */
    @GetMapping("/{id}/evaluations")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<EvaluationVO>> pageEvaluations(@PathVariable Long id,
                                                            PageQuery query) {
        return Result.success(studentArchiveService.pageEvaluations(id, query));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> create(@Valid @RequestBody StudentCreateDTO dto) {
        return Result.success("新增成功", studentService.create(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody StudentUpdateDTO dto) {
        studentService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        studentService.delete(id);
        return Result.success();
    }
}

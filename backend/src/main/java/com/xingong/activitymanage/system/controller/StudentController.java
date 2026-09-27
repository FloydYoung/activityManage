package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.dto.StudentUpdateDTO;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.vo.StudentVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生管理接口
 */
@RestController
@RequestMapping("/api/system/student")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<StudentVO>> page(StudentQuery query) {
        return Result.success(studentService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentVO> getById(@PathVariable Long id) {
        return Result.success(studentService.getById(id));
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

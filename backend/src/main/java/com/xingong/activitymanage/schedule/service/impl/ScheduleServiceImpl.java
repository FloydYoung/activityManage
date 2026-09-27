package com.xingong.activitymanage.schedule.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.schedule.constant.ScheduleConstants;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImport;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.schedule.parser.ScheduleHtmlParser;
import com.xingong.activitymanage.schedule.parser.ScheduleParseResult;
import com.xingong.activitymanage.schedule.service.ScheduleService;
import com.xingong.activitymanage.schedule.vo.ScheduleImportVO;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 课表服务实现（导入 + 查询，不含并发控制）
 */
@Service
public class ScheduleServiceImpl implements ScheduleService {

    private final ScheduleMapper scheduleMapper;
    private final SysFileMapper sysFileMapper;
    private final StudentMapper studentMapper;
    private final ScheduleHtmlParser scheduleHtmlParser;

    @Value("${file.upload-dir:upload/schedule}")
    private String uploadDir;

    public ScheduleServiceImpl(ScheduleMapper scheduleMapper,
                               SysFileMapper sysFileMapper,
                               StudentMapper studentMapper,
                               ScheduleHtmlParser scheduleHtmlParser) {
        this.scheduleMapper = scheduleMapper;
        this.sysFileMapper = sysFileMapper;
        this.studentMapper = studentMapper;
        this.scheduleHtmlParser = scheduleHtmlParser;
    }

    @Override
    @Transactional
    public ScheduleImportVO importSchedule(MultipartFile file) {
        StudentVO student = requireCurrentStudent();
        Long studentId = student.getId();
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件为空");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("文件读取失败");
        }
        // 解析（结构严重错误直接抛异常，事务回滚，旧课表保留）
        ScheduleParseResult result = scheduleHtmlParser.parse(new String(bytes, StandardCharsets.UTF_8));

        // 保存文件（磁盘 + sys_file）
        SysFile sysFile = saveFile(file, bytes, student.getUserId());

        List<ScheduleCourse> courses = result.getCourses();
        List<ScheduleImportError> errors = result.getErrors();
        int successCount = courses.size();
        int failCount = errors.size();
        int importStatus = failCount == 0 ? ScheduleConstants.IMPORT_SUCCESS : ScheduleConstants.IMPORT_PARTIAL;

        // 新建导入批次
        ScheduleImport scheduleImport = new ScheduleImport();
        scheduleImport.setStudentId(studentId);
        scheduleImport.setFileId(sysFile.getId());
        scheduleImport.setImportStatus(importStatus);
        scheduleImport.setTotalCount(successCount + failCount);
        scheduleImport.setSuccessCount(successCount);
        scheduleImport.setFailCount(failCount);
        scheduleMapper.insertImport(scheduleImport);
        Long importId = scheduleImport.getId();

        // 整体替换旧课表：删除旧 → 保存新（同一事务）
        scheduleMapper.deleteCoursesByStudentId(studentId);
        if (!courses.isEmpty()) {
            for (ScheduleCourse course : courses) {
                course.setStudentId(studentId);
                course.setImportId(importId);
            }
            scheduleMapper.insertCourseBatch(courses);
        }

        // 记录逐单元格错误
        if (!errors.isEmpty()) {
            for (ScheduleImportError error : errors) {
                error.setImportId(importId);
            }
            scheduleMapper.insertErrorBatch(errors);
        }

        ScheduleImportVO vo = new ScheduleImportVO();
        vo.setImportId(importId);
        vo.setImportStatus(importStatus);
        vo.setTotalCount(successCount + failCount);
        vo.setSuccessCount(successCount);
        vo.setFailCount(failCount);
        return vo;
    }

    @Override
    public List<ScheduleCourse> getMySchedule() {
        Long studentId = requireCurrentStudent().getId();
        return scheduleMapper.selectCoursesByStudentId(studentId);
    }

    @Override
    public List<ScheduleImportError> listImportErrors(Long importId) {
        Long studentId = requireCurrentStudent().getId();
        ScheduleImport scheduleImport = scheduleMapper.selectImportById(importId);
        // 越权防护：导入记录不存在或不属于当前学生，一律视为「不存在」
        if (scheduleImport == null || !Objects.equals(scheduleImport.getStudentId(), studentId)) {
            throw new BusinessException("导入记录不存在");
        }
        return scheduleMapper.selectErrorsByImportId(importId);
    }

    /** 保存文件到磁盘并写入 sys_file */
    private SysFile saveFile(MultipartFile file, byte[] bytes, Long uploaderId) {
        String originalName = file.getOriginalFilename();
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf('.'));
        }
        String storageName = UUID.randomUUID().toString().replace("-", "") + ext;
        String storagePath = uploadDir + "/" + storageName;
        try {
            Path dir = Paths.get(uploadDir);
            Files.createDirectories(dir);
            Files.write(Paths.get(storagePath), bytes);
        } catch (IOException e) {
            throw new BusinessException("文件保存失败");
        }

        SysFile sysFile = new SysFile();
        sysFile.setOriginalName(originalName);
        sysFile.setStorageName(storageName);
        sysFile.setStoragePath(storagePath);
        sysFile.setContentType(file.getContentType());
        sysFile.setFileSize((long) bytes.length);
        sysFile.setUploaderId(uploaderId);
        sysFileMapper.insert(sysFile);
        return sysFile;
    }

    /** 根据当前登录用户解析学生（防止前端伪造 studentId） */
    private StudentVO requireCurrentStudent() {
        Long userId = SecurityUtils.getUserId();
        StudentVO student = studentMapper.selectByUserId(userId);
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        return student;
    }
}

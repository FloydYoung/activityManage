package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.XlsxUtils;
import com.xingong.activitymanage.system.dto.StudentImportConfirmDTO;
import com.xingong.activitymanage.system.service.StudentImportService;
import com.xingong.activitymanage.system.vo.StudentImportPreviewVO;
import com.xingong.activitymanage.system.vo.StudentImportResultVO;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 学生名单批量导入接口（ADMIN）。
 */
@RestController
@RequestMapping("/api/system/student/import")
public class StudentImportController {

    private static final String[] TEMPLATE_HEADERS = {"学号", "姓名", "手机号", "专业", "年级", "班级", "专业编码", "组织编码"};

    private final StudentImportService studentImportService;

    public StudentImportController(StudentImportService studentImportService) {
        this.studentImportService = studentImportService;
    }

    /** 下载 xlsx 模板；第二行为填写说明，导入时会自动忽略 */
    @GetMapping("/template")
    @RequiresRole(Constants.ROLE_ADMIN)
    public ResponseEntity<byte[]> template() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{
                "填写说明：学号、姓名、年级、班级必填，专业名称和专业编码至少填一项。重名或重码请填直属学院或系的组织编码。登录账号使用学号",
                "", "", "", "", "", "", ""
        });
        byte[] bytes = XlsxUtils.writeSheet("学生名单", TEMPLATE_HEADERS, rows);
        return download(bytes, "student-import-template.xlsx");
    }

    /** 上传并校验，返回预览批次；不写数据库 */
    @PostMapping("/preview")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentImportPreviewVO> preview(@RequestParam("file") MultipartFile file) {
        return Result.success(studentImportService.preview(file));
    }

    /** 确认导入：逐行事务，只处理预览中可导入的行 */
    @PostMapping("/confirm")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentImportResultVO> confirm(@Valid @RequestBody StudentImportConfirmDTO dto) {
        return Result.success(studentImportService.confirm(dto.getSessionId()));
    }

    @GetMapping("/result/{sessionId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<StudentImportResultVO> result(@PathVariable String sessionId) {
        return Result.success(studentImportService.result(sessionId));
    }

    /** 临时密码仅允许批次创建管理员下载 */
    @GetMapping("/credentials/{sessionId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public ResponseEntity<byte[]> credentials(@PathVariable String sessionId) {
        byte[] bytes = studentImportService.credentials(sessionId);
        return download(bytes, "student-credentials.xlsx");
    }

    @GetMapping("/failures/{sessionId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public ResponseEntity<byte[]> failures(@PathVariable String sessionId) {
        byte[] bytes = studentImportService.failures(sessionId);
        return download(bytes, "student-import-failures.xlsx");
    }

    private static ResponseEntity<byte[]> download(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename, StandardCharsets.UTF_8)
                                .build().toString())
                .body(bytes);
    }
}

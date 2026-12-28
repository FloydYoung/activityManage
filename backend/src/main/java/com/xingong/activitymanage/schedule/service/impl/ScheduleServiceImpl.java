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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 课表服务实现（导入 + 查询，不含并发控制）
 */
@Service
public class ScheduleServiceImpl implements ScheduleService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleServiceImpl.class);

    /** 课表文件允许的扩展名（统一小写后比较）。实际内容必须是 HTML 表格，由解析器最终判定。 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("xls", "xlsx", "html", "htm");

    /** 多重后缀中不允许出现的高风险后缀：可执行/脚本/重复的课表或网页后缀 */
    private static final Set<String> RISKY_INNER_EXTENSIONS = Set.of(
            "exe", "com", "bat", "cmd", "sh", "ps1", "js", "vbs",
            "jsp", "jspx", "php", "phtml", "asp", "aspx",
            "jar", "class", "war", "dll", "scr", "msi", "hta",
            "html", "htm", "xls", "xlsx");

    /** sys_file.original_name 列长度 */
    private static final int MAX_ORIGINAL_NAME_LENGTH = 255;

    /** sys_file.content_type 列长度 */
    private static final int MAX_CONTENT_TYPE_LENGTH = 100;

    /** 内容嗅探范围：只检查文件头部 */
    private static final int SNIFF_LENGTH = 8 * 1024;

    /** 常见二进制文件签名：真 XLS/XLSX、PDF、图片等不允许伪装成课表 */
    private static final byte[][] BINARY_SIGNATURES = {
            {0x50, 0x4B, 0x03, 0x04}, // zip（真 xlsx/docx）
            {0x50, 0x4B, 0x05, 0x06}, // 空 zip
            {0x50, 0x4B, 0x07, 0x08}, // 分卷 zip
            {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1}, // OLE（真 xls）
            {0x25, 0x50, 0x44, 0x46}, // %PDF
            {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, // PNG
            {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, // JPEG
            {0x47, 0x49, 0x46, 0x38} // GIF
    };

    private final ScheduleMapper scheduleMapper;
    private final SysFileMapper sysFileMapper;
    private final StudentMapper studentMapper;
    private final ScheduleHtmlParser scheduleHtmlParser;

    @Value("${file.upload-dir:upload/schedule}")
    private String uploadDir;

    /** 与 Spring multipart 上限保持一致，避免超限时落入兜底异常 */
    @Value("${spring.servlet.multipart.max-file-size:10MB}")
    private String maxFileSize;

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

        // 扩展名白名单 + 文件名清洗（存储路径只使用服务端 UUID + 白名单后缀）
        String originalName = sanitizeFileName(file.getOriginalFilename());
        String ext = extractExtension(originalName);

        long maxBytes = maxUploadBytes();
        if (file.getSize() > maxBytes) {
            throw new BusinessException("文件大小不能超过" + maxFileSize);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("文件读取失败");
        }
        if (bytes.length > maxBytes) {
            throw new BusinessException("文件大小不能超过" + maxFileSize);
        }

        // 内容嗅探：拒绝伪装成课表的二进制文件；最终合法性仍由解析器判定
        validateContent(bytes);
        // 解析（结构严重错误直接抛异常，此时尚未写盘，不会留下文件/记录）
        ScheduleParseResult result = scheduleHtmlParser.parse(new String(bytes, StandardCharsets.UTF_8));

        String storageName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path storedFile = writeFile(storageName, bytes);
        // 事务可能在本方法返回后才提交：用事务同步在最终回滚（含提交阶段失败）时清理本次文件
        registerRollbackCleanup(storedFile);

        // 保存 sys_file 记录（与写盘文件一一对应）
        SysFile sysFile = recordFile(originalName, storageName, bytes, file.getContentType(), student.getUserId());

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

    // ---------- 上传校验与文件存储 ----------

    /** 清洗原始文件名：仅用于元数据，绝不参与物理路径；去掉浏览器可能携带的目录前缀 */
    private String sanitizeFileName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException("文件名不合法");
        }
        for (int i = 0; i < originalName.length(); i++) {
            char c = originalName.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new BusinessException("文件名包含非法字符");
            }
        }
        String name = originalName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            throw new BusinessException("文件名不合法");
        }
        if (name.length() > MAX_ORIGINAL_NAME_LENGTH) {
            throw new BusinessException("文件名过长");
        }
        return name;
    }

    /** 取最后一个点后的扩展名并做白名单校验（大小写不敏感） */
    private String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0 || dot == fileName.length() - 1) {
            throw new BusinessException("文件缺少有效的扩展名");
        }
        String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException("仅支持教务系统导出的课表文件（.xls/.xlsx/.html/.htm）");
        }
        // 多重后缀策略：只认最后一个后缀；前面若含连续点或高风险后缀（exe/html/xls…）一律拒绝
        String inner = fileName.substring(0, dot);
        if (fileName.contains("..") || hasRiskyInnerExtension(inner)) {
            throw new BusinessException("文件名包含可疑的多重后缀");
        }
        return ext;
    }

    /** inner 为最后一个点之前的部分，按点分段检查是否含高风险后缀 */
    private boolean hasRiskyInnerExtension(String inner) {
        for (String segment : inner.split("\\.")) {
            if (!segment.isEmpty() && RISKY_INNER_EXTENSIONS.contains(segment.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** 读取 multipart 上限（默认 10MB），与 application.yml 配置保持一致 */
    private long maxUploadBytes() {
        try {
            return DataSize.parse(maxFileSize).toBytes();
        } catch (IllegalArgumentException e) {
            return DataSize.ofMegabytes(10).toBytes();
        }
    }

    /** 二进制签名 / NUL 字节嗅探；不依赖客户端 Content-Type */
    private void validateContent(byte[] bytes) {
        if (bytes.length == 0) {
            throw new BusinessException("文件为空");
        }
        int sniff = Math.min(bytes.length, SNIFF_LENGTH);
        for (int i = 0; i < sniff; i++) {
            if (bytes[i] == 0) {
                throw new BusinessException("文件内容不是有效的课表网页");
            }
        }
        for (byte[] signature : BINARY_SIGNATURES) {
            if (startsWith(bytes, signature)) {
                throw new BusinessException("文件内容不是有效的课表网页");
            }
        }
    }

    private boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** 仅保留长度合法且无控制字符的 Content-Type 作为元数据，不参与任何安全判断 */
    private String sanitizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        String value = contentType.trim();
        if (value.isEmpty() || value.length() > MAX_CONTENT_TYPE_LENGTH) {
            return null;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return null;
            }
        }
        return value;
    }

    /** 写入磁盘：路径规范化并限制在上传目录内，CREATE_NEW 防止覆盖已有文件 */
    private Path writeFile(String storageName, byte[] bytes) {
        Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path target = baseDir.resolve(storageName).normalize();
        if (!baseDir.equals(target.getParent())) {
            throw new BusinessException("文件保存失败");
        }
        try {
            Files.createDirectories(baseDir);
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
            return target;
        } catch (IOException e) {
            deleteQuietly(target);
            throw new BusinessException("文件保存失败");
        }
    }

    /** 写入 sys_file；插入失败时由调用方统一清理本次文件 */
    private SysFile recordFile(String originalName, String storageName, byte[] bytes,
                               String contentType, Long uploaderId) {
        SysFile sysFile = new SysFile();
        sysFile.setOriginalName(originalName);
        sysFile.setStorageName(storageName);
        sysFile.setStoragePath(uploadDir + "/" + storageName);
        sysFile.setContentType(sanitizeContentType(contentType));
        sysFile.setFileSize((long) bytes.length);
        sysFile.setUploaderId(uploaderId);
        sysFileMapper.insert(sysFile);
        return sysFile;
    }

    /** 注册事务完成回调：只有最终提交成功才保留本次文件 */
    private void registerRollbackCleanup(Path storedFile) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // 方法本身声明了 @Transactional，正常不会走到这里；记录告警便于排查异常调用方
            log.warn("当前无活动事务，无法注册上传文件回滚清理：{}", storedFile);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    deleteAfterRollback(storedFile);
                }
            }
        });
    }

    /** 事务回滚后清理本次请求的唯一文件；清理失败只记录日志，不覆盖原始异常 */
    private void deleteAfterRollback(Path storedFile) {
        try {
            if (Files.deleteIfExists(storedFile)) {
                log.info("事务未提交，已清理本次上传的课表文件：{}", storedFile);
            }
        } catch (IOException e) {
            log.warn("事务未提交，但清理本次上传文件失败，可能产生孤儿文件：{}", storedFile, e);
        }
    }

    /** 写盘失败时清理可能存在的半成品；清理失败不得覆盖原始异常 */
    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 磁盘文件删除失败不影响原始异常与数据库回滚
        }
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

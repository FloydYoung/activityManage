package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.common.util.XlsxReader;
import com.xingong.activitymanage.common.util.XlsxUtils;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.entity.Student;
import com.xingong.activitymanage.system.entity.StudentImportBatch;
import com.xingong.activitymanage.system.entity.StudentImportRow;
import com.xingong.activitymanage.system.mapper.GradeMapper;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.mapper.StudentClassMapper;
import com.xingong.activitymanage.system.mapper.StudentImportMapper;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.StudentImportService;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.vo.ClassVO;
import com.xingong.activitymanage.system.vo.GradeVO;
import com.xingong.activitymanage.system.vo.MajorVO;
import com.xingong.activitymanage.system.vo.StudentImportPreviewVO;
import com.xingong.activitymanage.system.vo.StudentImportResultRowVO;
import com.xingong.activitymanage.system.vo.StudentImportResultVO;
import com.xingong.activitymanage.system.vo.StudentImportRowVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 学生名单批量导入实现。
 *
 * <p>批次与逐行结果持久化在 MySQL；预览只写批次/明细，不创建账号。确认时用条件
 * UPDATE 原子抢占批次，逐行调用 StudentService.createImported（账号/档案/角色同一事务）。
 * 临时密码使用 AES-GCM 加密后保存，明文不写库/日志；旧 Redis 首次改密标记在启动时
 * 由 PasswordChangeStateMigration 迁移到数据库。</p>
 */
@Service
public class StudentImportServiceImpl implements StudentImportService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final int MAX_DATA_ROWS = 1000;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] REQUIRED_HEADERS = {"学号", "姓名", "年级", "班级"};

    /*
     * 与数据库实际列宽保持一致（见 db/schema.sql）：
     * student.student_no VARCHAR(30)、sys_user.real_name VARCHAR(50)、sys_user.phone VARCHAR(20)、
     * major.major_name VARCHAR(100)、grade.grade_name VARCHAR(50)、student_class.class_name VARCHAR(100)。
     * 超长值不允许写入 student_import_row 对应列，避免 MySQL 严格模式下整批失败。
     */
    private static final int MAX_STUDENT_NO_LENGTH = 30;
    private static final int MAX_REAL_NAME_LENGTH = 50;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MAX_MAJOR_NAME_LENGTH = 100;
    private static final int MAX_GRADE_NAME_LENGTH = 50;
    private static final int MAX_CLASS_NAME_LENGTH = 100;
    private static final int MAX_IMPORT_MESSAGE_LENGTH = 500;

    private final SecureRandom random = new SecureRandom();

    private final StudentImportMapper importMapper;
    private final StudentCredentialCipher credentialCipher;
    private final StudentService studentService;
    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;
    private final MajorMapper majorMapper;
    private final GradeMapper gradeMapper;
    private final StudentClassMapper studentClassMapper;

    public StudentImportServiceImpl(StudentImportMapper importMapper,
                                    StudentCredentialCipher credentialCipher,
                                    StudentService studentService,
                                    StudentMapper studentMapper,
                                    SysUserMapper sysUserMapper,
                                    MajorMapper majorMapper,
                                    GradeMapper gradeMapper,
                                    StudentClassMapper studentClassMapper) {
        this.importMapper = importMapper;
        this.credentialCipher = credentialCipher;
        this.studentService = studentService;
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
        this.majorMapper = majorMapper;
        this.gradeMapper = gradeMapper;
        this.studentClassMapper = studentClassMapper;
    }

    @Override
    @Transactional
    public StudentImportPreviewVO preview(MultipartFile file) {
        validateFile(file);
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("文件读取失败");
        }
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') {
            throw new BusinessException("文件不是有效的 xlsx");
        }

        List<List<String>> sheet;
        try {
            sheet = XlsxReader.readFirstSheet(bytes);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("无法解析 Excel 文件：" + e.getMessage());
        }
        if (sheet.isEmpty()) {
            throw new BusinessException("Excel 文件为空");
        }

        Map<String, Integer> headerIndex = buildHeaderIndex(sheet.get(0));
        List<String> missing = new ArrayList<>();
        for (String header : REQUIRED_HEADERS) {
            if (!headerIndex.containsKey(header)) {
                missing.add(header);
            }
        }
        if (!headerIndex.containsKey("专业") && !headerIndex.containsKey("专业编码")) {
            missing.add("专业或专业编码");
        }
        if (!missing.isEmpty()) {
            throw new BusinessException("缺少必填表头：" + String.join("、", missing));
        }

        List<ParsedRow> rows = new ArrayList<>();
        for (int i = 1; i < sheet.size(); i++) {
            List<String> cells = sheet.get(i);
            if (isBlankRow(cells) || isInstructionRow(cells)) {
                continue;
            }
            if (rows.size() >= MAX_DATA_ROWS) {
                throw new BusinessException("数据行数不能超过 " + MAX_DATA_ROWS + " 行");
            }
            ParsedRow row = new ParsedRow();
            row.rowNum = i + 1;
            row.studentNo = cell(cells, headerIndex, "学号");
            row.realName = cell(cells, headerIndex, "姓名");
            row.phone = cell(cells, headerIndex, "手机号");
            row.majorName = cell(cells, headerIndex, "专业");
            row.majorCode = cell(cells, headerIndex, "专业编码");
            row.organizationCode = cell(cells, headerIndex, "组织编码");
            row.gradeName = cell(cells, headerIndex, "年级");
            row.className = cell(cells, headerIndex, "班级");
            rows.add(row);
        }
        if (rows.isEmpty()) {
            throw new BusinessException("Excel 中没有可导入的数据行");
        }

        markDuplicateRows(rows);
        OrgIndex orgIndex = loadOrgIndex();
        for (ParsedRow row : rows) {
            if (row.status == null) {
                evaluateRow(row, orgIndex);
            }
        }

        Long adminUserId = SecurityUtils.getUserId();
        if (adminUserId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "未登录");
        }
        StudentImportBatch batch = new StudentImportBatch();
        batch.setBatchNo(UUID.randomUUID().toString().replace("-", ""));
        batch.setAdminUserId(adminUserId);
        batch.setStatus("PREVIEW");
        batch.setExpiresAt(LocalDateTime.now().plusMinutes(30));
        batch.setSourceFilename(truncate(file.getOriginalFilename(), 255));
        batch.setFileSize((long) bytes.length);
        batch.setFileSha256(sha256(bytes));
        batch.setTotalCount(rows.size());
        batch.setSuccessCount(0);
        batch.setSkippedCount(0);
        batch.setFailedCount(0);
        importMapper.insertBatch(batch);

        List<StudentImportRow> entities = new ArrayList<>();
        for (ParsedRow row : rows) {
            entities.add(toEntity(batch.getId(), row));
        }
        importMapper.insertRows(entities);
        cleanupExpired();
        return toPreview(batch, entities);
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要导入的文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("文件大小不能超过10MB");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith(".xlsx")) {
            throw new BusinessException("仅支持 .xlsx 文件");
        }
    }

    private Map<String, Integer> buildHeaderIndex(List<String> headerCells) {
        Map<String, Integer> result = new HashMap<>();
        for (int i = 0; i < headerCells.size(); i++) {
            String name = headerCells.get(i) == null ? "" : headerCells.get(i).trim();
            if (!name.isEmpty()) {
                result.putIfAbsent(name, i);
            }
        }
        return result;
    }

    private boolean isBlankRow(List<String> cells) {
        for (String cell : cells) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean isInstructionRow(List<String> cells) {
        return !cells.isEmpty() && cells.get(0) != null && cells.get(0).trim().startsWith("填写说明");
    }

    private String cell(List<String> cells, Map<String, Integer> headers, String name) {
        Integer index = headers.get(name);
        if (index == null || index >= cells.size()) {
            return "";
        }
        String value = cells.get(index);
        return value == null ? "" : value.trim();
    }

    private void markDuplicateRows(List<ParsedRow> rows) {
        Map<String, List<ParsedRow>> groups = new HashMap<>();
        for (ParsedRow row : rows) {
            if (row.studentNo != null && !row.studentNo.isEmpty()) {
                groups.computeIfAbsent(row.studentNo, key -> new ArrayList<>()).add(row);
            }
        }
        for (List<ParsedRow> group : groups.values()) {
            if (group.size() > 1) {
                for (ParsedRow row : group) {
                    row.status = "INVALID";
                    row.message = "文件内学号重复";
                }
            }
        }
    }

    private void evaluateRow(ParsedRow row, OrgIndex orgIndex) {
        // 先一次性收集所有长度错误，确保同一行多个超长字段都能展示给管理员。
        List<String> lengthErrors = collectLengthErrors(row);
        if (!lengthErrors.isEmpty()) {
            invalid(row, String.join("；", lengthErrors));
            return;
        }
        if (row.studentNo.isEmpty()) {
            invalid(row, "学号不能为空");
            return;
        }
        if (row.realName.isEmpty()) {
            invalid(row, "姓名不能为空");
            return;
        }
        if (row.majorName.isEmpty() && row.majorCode.isEmpty()) {
            invalid(row, "专业和专业编码至少填写一项");
            return;
        }
        if (row.gradeName.isEmpty()) {
            invalid(row, "年级不能为空");
            return;
        }
        if (row.className.isEmpty()) {
            invalid(row, "班级不能为空");
            return;
        }
        if (!resolveClass(row, orgIndex)) {
            return;
        }

        int existingStudent = studentMapper.countByStudentNo(row.studentNo, null);
        if (existingStudent > 0) {
            StudentVO existing = studentMapper.selectByStudentNo(row.studentNo);
            if (existing == null) {
                conflict(row, "学生档案关联账号异常，需人工处理");
            } else if (existing.getUsername() == null || !row.studentNo.equals(existing.getUsername())) {
                conflict(row, "学生已存在，但登录账号与学号不一致，需人工处理");
            } else if (!row.realName.equals(existing.getRealName())) {
                conflict(row, "学号已存在但姓名不一致，需人工处理");
            } else {
                row.status = "SKIP";
                row.message = "学生已存在";
            }
            return;
        }
        if (sysUserMapper.selectByUsername(row.studentNo) != null) {
            conflict(row, "登录账号已被其他系统用户占用，需人工处理");
            return;
        }
        row.status = "IMPORTABLE";
        row.message = "可导入";
    }

    private List<String> collectLengthErrors(ParsedRow row) {
        List<String> errors = new ArrayList<>();
        addLengthError(errors, "学号", row.studentNo, MAX_STUDENT_NO_LENGTH);
        addLengthError(errors, "姓名", row.realName, MAX_REAL_NAME_LENGTH);
        addLengthError(errors, "手机号", row.phone, MAX_PHONE_LENGTH);
        addLengthError(errors, "专业编码", row.majorCode, 50);
        addLengthError(errors, "组织编码", row.organizationCode, 64);
        addLengthError(errors, "专业", row.majorName, MAX_MAJOR_NAME_LENGTH);
        addLengthError(errors, "年级", row.gradeName, MAX_GRADE_NAME_LENGTH);
        addLengthError(errors, "班级", row.className, MAX_CLASS_NAME_LENGTH);
        return errors;
    }

    private void addLengthError(List<String> errors, String fieldName, String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            errors.add(fieldName + "长度不能超过" + maxLength + "位（当前" + value.length() + "位）");
        }
    }

    /** 超长字段不写入窄列；原始内容不静默截断，错误原因由 message 明确说明。 */
    private String safeColumnValue(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return null;
    }

    private boolean resolveClass(ParsedRow row, OrgIndex orgIndex) {
        List<MajorVO> matches = orgIndex.majors.stream()
                .filter(m -> row.majorName.isEmpty() || row.majorName.equalsIgnoreCase(m.getMajorName().trim()))
                .filter(m -> row.majorCode.isEmpty() || row.majorCode.equalsIgnoreCase(m.getMajorCode()))
                .filter(m -> row.organizationCode.isEmpty() || row.organizationCode.equalsIgnoreCase(m.getOrganizationCode()))
                .toList();
        if (matches.isEmpty()) {
            invalid(row, "专业不存在或专业、专业编码与组织编码不匹配");
            return false;
        }
        if (matches.size() > 1) {
            invalid(row, "匹配到多个专业，请补充直属学院或系的组织编码、专业编码");
            return false;
        }
        MajorVO major = matches.get(0);
        row.majorName = major.getMajorName().trim();
        GradeVO grade = orgIndex.grades.get(gradeKey(major.getId(), row.gradeName));
        if (grade == null) {
            invalid(row, "年级不存在或不属于该专业");
            return false;
        }
        ClassVO clazz = orgIndex.classes.get(classKey(grade.getId(), row.className));
        if (clazz == null) {
            invalid(row, "班级不存在或不属于该年级");
            return false;
        }
        row.classId = clazz.getId();
        return true;
    }

    private OrgIndex loadOrgIndex() {
        OrgIndex index = new OrgIndex();
        index.majors = majorMapper.selectMajorList();
        for (GradeVO grade : gradeMapper.selectGradeList(null)) {
            if (grade.getGradeName() != null) {
                index.grades.put(gradeKey(grade.getMajorId(), grade.getGradeName().trim()), grade);
            }
        }
        for (ClassVO clazz : studentClassMapper.selectClassList(null)) {
            if (clazz.getClassName() != null) {
                index.classesById.put(clazz.getId(), clazz);
                index.classes.put(classKey(clazz.getGradeId(), clazz.getClassName().trim()), clazz);
            }
        }
        return index;
    }

    private String gradeKey(Long majorId, String gradeName) {
        return majorId + "|" + gradeName;
    }

    private String classKey(Long gradeId, String className) {
        return gradeId + "|" + className;
    }

    private void invalid(ParsedRow row, String message) {
        row.status = "INVALID";
        row.message = message;
    }

    private void conflict(ParsedRow row, String message) {
        row.status = "CONFLICT";
        row.message = message;
    }

    private StudentImportRow toEntity(Long batchId, ParsedRow row) {
        StudentImportRow entity = new StudentImportRow();
        entity.setBatchId(batchId);
        entity.setRowNum(row.rowNum);
        // student_import_row 的列宽小于学生档案/组织表，超长原始值不能直接落库；
        // 置空并保留 message 中的字段名+限制+实际长度，避免整批导入因单行超长失败。
        entity.setStudentNo(safeColumnValue(row.studentNo, MAX_STUDENT_NO_LENGTH));
        entity.setRealName(safeColumnValue(row.realName, MAX_REAL_NAME_LENGTH));
        entity.setPhone(safeColumnValue(row.phone, MAX_PHONE_LENGTH));
        entity.setMajorName(safeColumnValue(row.majorName, MAX_MAJOR_NAME_LENGTH));
        entity.setGradeName(safeColumnValue(row.gradeName, MAX_GRADE_NAME_LENGTH));
        entity.setClassName(safeColumnValue(row.className, MAX_CLASS_NAME_LENGTH));
        entity.setClassId(row.classId);
        entity.setStatus(row.status);
        entity.setMessage(truncate(row.message, MAX_IMPORT_MESSAGE_LENGTH));
        return entity;
    }

    private StudentImportPreviewVO toPreview(StudentImportBatch batch,
                                             List<StudentImportRow> rows) {
        StudentImportPreviewVO vo = new StudentImportPreviewVO();
        vo.setSessionId(batch.getBatchNo());
        vo.setExpiresAt(batch.getExpiresAt().format(TIME_FORMAT));
        int importable = 0;
        int skipped = 0;
        int conflict = 0;
        int invalid = 0;
        List<StudentImportRowVO> rowVOs = new ArrayList<>();
        for (StudentImportRow row : rows) {
            if ("IMPORTABLE".equals(row.getStatus())) importable++;
            else if ("SKIP".equals(row.getStatus())) skipped++;
            else if ("CONFLICT".equals(row.getStatus())) conflict++;
            else invalid++;
            rowVOs.add(toRowVO(row));
        }
        vo.setTotal(rows.size());
        vo.setImportable(importable);
        vo.setSkipped(skipped);
        vo.setConflict(conflict);
        vo.setInvalid(invalid);
        vo.setRows(rowVOs);
        return vo;
    }

    private StudentImportRowVO toRowVO(StudentImportRow row) {
        StudentImportRowVO vo = new StudentImportRowVO();
        vo.setRowNum(row.getRowNum());
        vo.setStudentNo(row.getStudentNo());
        vo.setRealName(row.getRealName());
        vo.setPhone(row.getPhone());
        vo.setMajorName(row.getMajorName());
        vo.setGradeName(row.getGradeName());
        vo.setClassName(row.getClassName());
        vo.setStatus(row.getStatus());
        vo.setMessage(row.getMessage());
        return vo;
    }

    @Override
    public StudentImportResultVO confirm(String sessionId) {
        StudentImportBatch batch = requireBatch(sessionId);
        if ("COMPLETED".equals(batch.getStatus())) {
            return toResult(batch, importMapper.selectRowsByBatchId(batch.getId()));
        }
        if ("PROCESSING".equals(batch.getStatus())) {
            throw new BusinessException("该批次正在处理中，请勿重复提交");
        }
        if (!"PREVIEW".equals(batch.getStatus())) {
            throw new BusinessException("该批次不可重复确认");
        }

        int claimed = importMapper.markProcessing(batch.getBatchNo(), LocalDateTime.now());
        if (claimed == 0) {
            batch = requireBatch(sessionId);
            if ("COMPLETED".equals(batch.getStatus())) {
                return toResult(batch, importMapper.selectRowsByBatchId(batch.getId()));
            }
            throw new BusinessException("该批次已确认、正在处理或已过期");
        }

        List<StudentImportRow> rows = importMapper.selectRowsByBatchId(batch.getId());
        if (rows.stream().noneMatch(row -> "IMPORTABLE".equals(row.getStatus()))) {
            importMapper.updateBatchFailed(batch.getId(), "没有可导入的数据行", LocalDateTime.now());
            throw new BusinessException("没有可导入的数据行，请修改文件后重新预览");
        }
        try {
            credentialCipher.validateConfigured();
        } catch (BusinessException e) {
            importMapper.updateBatchFailed(batch.getId(), e.getMessage(), LocalDateTime.now());
            throw e;
        }

        OrgIndex orgIndex = loadOrgIndex();
        List<StudentImportResultRowVO> results = new ArrayList<>();
        int success = 0;
        int skipped = 0;
        int failed = 0;
        try {
            for (StudentImportRow row : rows) {
                if (!"IMPORTABLE".equals(row.getStatus())) {
                    String resultStatus = "SKIP".equals(row.getStatus()) ? "SKIPPED" : "FAILED";
                    results.add(resultRow(row, resultStatus, row.getMessage()));
                    if ("SKIPPED".equals(resultStatus)) skipped++;
                    else failed++;
                    continue;
                }

                ParsedRow parsed = toParsed(row);
                String recheck = recheckRow(parsed, orgIndex);
                if (recheck != null) {
                    row.setClassId(parsed.classId);
                    importMapper.updateRowResult(row.getId(), "FAILED", recheck, null, null, null);
                    results.add(resultRow(row, "FAILED", recheck));
                    failed++;
                    continue;
                }

                String password = randomPassword();
                String ciphertext;
                try {
                    ciphertext = credentialCipher.encrypt(password);
                } catch (BusinessException e) {
                    importMapper.updateRowResult(row.getId(), "FAILED", e.getMessage(), null, null, null);
                    results.add(resultRow(row, "FAILED", e.getMessage()));
                    failed++;
                    continue;
                }

                StudentCreateDTO dto = new StudentCreateDTO();
                dto.setUsername(parsed.studentNo);
                dto.setPassword(password);
                dto.setRealName(parsed.realName);
                dto.setStudentNo(parsed.studentNo);
                dto.setClassId(parsed.classId);
                dto.setPhone(blankToNull(parsed.phone));
                try {
                    Long studentId = studentService.createImported(dto);
                    Student student = studentMapper.selectById(studentId);
                    Long userId = student == null ? null : student.getUserId();
                    importMapper.updateRowResult(row.getId(), "SUCCESS", "导入成功",
                            studentId, userId, ciphertext);
                    results.add(resultRow(row, "SUCCESS", "导入成功"));
                    success++;
                } catch (BusinessException e) {
                    importMapper.updateRowResult(row.getId(), "FAILED", e.getMessage(), null, null, null);
                    results.add(resultRow(row, "FAILED", e.getMessage()));
                    failed++;
                } catch (RuntimeException e) {
                    importMapper.updateRowResult(row.getId(), "FAILED", "数据写入失败，已回滚本行", null, null, null);
                    results.add(resultRow(row, "FAILED", "数据写入失败，已回滚本行"));
                    failed++;
                }
            }

            importMapper.updateBatchCompleted(batch.getId(), success, skipped, failed, LocalDateTime.now());
        } catch (RuntimeException e) {
            importMapper.updateBatchFailed(batch.getId(), "导入过程中发生异常", LocalDateTime.now());
            throw e;
        }

        batch.setStatus("COMPLETED");
        batch.setSuccessCount(success);
        batch.setSkippedCount(skipped);
        batch.setFailedCount(failed);
        // 重新读取已更新的明细，避免用预览态 IMPORTABLE 计算成功/失败
        return toResult(batch, importMapper.selectRowsByBatchId(batch.getId()));
    }

    private ParsedRow toParsed(StudentImportRow row) {
        ParsedRow parsed = new ParsedRow();
        parsed.rowNum = row.getRowNum();
        parsed.studentNo = row.getStudentNo() == null ? "" : row.getStudentNo();
        parsed.realName = row.getRealName() == null ? "" : row.getRealName();
        parsed.phone = row.getPhone() == null ? "" : row.getPhone();
        parsed.majorName = row.getMajorName() == null ? "" : row.getMajorName();
        parsed.gradeName = row.getGradeName() == null ? "" : row.getGradeName();
        parsed.className = row.getClassName() == null ? "" : row.getClassName();
        parsed.classId = row.getClassId();
        parsed.status = row.getStatus();
        parsed.message = row.getMessage();
        return parsed;
    }

    private String recheckRow(ParsedRow row, OrgIndex orgIndex) {
        // 确认时按预览保存的班级主键核对完整学籍路径，禁止按同名专业重新选班。
        ClassVO selected = orgIndex.classesById.get(row.classId);
        if (selected == null || !row.majorName.equals(selected.getMajorName().trim())
                || !row.gradeName.equals(selected.getGradeName().trim())
                || !row.className.equals(selected.getClassName().trim())) {
            return "预览后专业、年级或班级已变化，请重新预览";
        }
        if (studentMapper.countByStudentNo(row.studentNo, null) > 0) {
            return "预览后学生已存在，请重新预览";
        }
        if (sysUserMapper.selectByUsername(row.studentNo) != null) {
            return "预览后登录账号已被占用，请重新预览";
        }
        return null;
    }

    private StudentImportResultRowVO resultRow(StudentImportRow row, String status, String message) {
        StudentImportResultRowVO vo = new StudentImportResultRowVO();
        vo.setRowNum(row.getRowNum());
        vo.setStudentNo(row.getStudentNo());
        vo.setRealName(row.getRealName());
        vo.setStatus(status);
        vo.setMessage(message);
        return vo;
    }

    @Override
    public StudentImportResultVO result(String sessionId) {
        StudentImportBatch batch = requireFinished(sessionId);
        return toResult(batch, importMapper.selectRowsByBatchId(batch.getId()));
    }

    private StudentImportResultVO toResult(StudentImportBatch batch, List<StudentImportRow> rows) {
        List<StudentImportResultRowVO> results = new ArrayList<>();
        int success = 0;
        int skipped = 0;
        int failed = 0;
        boolean hasCredentials = false;
        for (StudentImportRow row : rows) {
            String status;
            if ("SUCCESS".equals(row.getStatus())) {
                status = "SUCCESS";
                success++;
                if (row.getCredentialCiphertext() != null && !row.getCredentialCiphertext().isBlank()) {
                    hasCredentials = true;
                }
            } else if ("SKIP".equals(row.getStatus())) {
                status = "SKIPPED";
                skipped++;
            } else {
                status = "FAILED";
                failed++;
            }
            results.add(resultRow(row, status, row.getMessage()));
        }
        StudentImportResultVO vo = new StudentImportResultVO();
        vo.setSessionId(batch.getBatchNo());
        vo.setStatus(batch.getStatus());
        vo.setTotal(rows.size());
        vo.setSuccess(success);
        vo.setSkipped(skipped);
        vo.setFailed(failed);
        vo.setCredentialsAvailable(hasCredentials);
        vo.setFailuresAvailable(failed > 0);
        vo.setRows(results);
        return vo;
    }

    @Override
    public byte[] credentials(String sessionId) {
        StudentImportBatch batch = requireFinished(sessionId);
        List<StudentImportRow> rows = importMapper.selectRowsByBatchId(batch.getId());
        List<Object[]> data = new ArrayList<>();
        for (StudentImportRow row : rows) {
            if ("SUCCESS".equals(row.getStatus())
                    && row.getCredentialCiphertext() != null
                    && !row.getCredentialCiphertext().isBlank()) {
                String password = credentialCipher.decrypt(row.getCredentialCiphertext());
                data.add(new Object[]{row.getStudentNo(), row.getRealName(), password,
                        "请管理员安全交付给对应学生，学生首次登录必须修改密码"});
            }
        }
        if (data.isEmpty()) {
            throw new BusinessException("本批次没有可下载的临时密码");
        }
        byte[] bytes = XlsxUtils.writeSheet("账号凭据",
                new String[]{"学号", "姓名", "临时密码", "交付提示"}, data);
        // 只有成功生成下载内容后才记录下载时间；下载失败不会提前销毁凭据
        importMapper.markCredentialDownloaded(batch.getId(), LocalDateTime.now());
        return bytes;
    }

    @Override
    public byte[] failures(String sessionId) {
        StudentImportBatch batch = requireFinished(sessionId);
        List<StudentImportRow> rows = importMapper.selectRowsByBatchId(batch.getId());
        List<Object[]> data = new ArrayList<>();
        for (StudentImportRow row : rows) {
            if ("FAILED".equals(row.getStatus()) || "CONFLICT".equals(row.getStatus())
                    || "INVALID".equals(row.getStatus())) {
                data.add(new Object[]{row.getRowNum(), row.getStudentNo(), row.getRealName(),
                        row.getMessage()});
            }
        }
        if (data.isEmpty()) {
            throw new BusinessException("本批次没有失败数据");
        }
        return XlsxUtils.writeSheet("导入失败数据",
                new String[]{"Excel行号", "学号", "姓名", "失败原因"}, data);
    }

    private StudentImportBatch requireBatch(String sessionId) {
        cleanupExpired();
        StudentImportBatch batch = importMapper.selectBatchByNo(sessionId);
        if (batch == null) {
            throw new BusinessException("导入批次不存在或已过期");
        }
        Long currentAdmin = SecurityUtils.getUserId();
        if (currentAdmin == null || !currentAdmin.equals(batch.getAdminUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权访问该导入批次");
        }
        if (batch.getExpiresAt().isBefore(LocalDateTime.now())) {
            importMapper.deleteExpiredBatches(LocalDateTime.now());
            throw new BusinessException("导入批次已过期，请重新上传");
        }
        return batch;
    }

    private StudentImportBatch requireFinished(String sessionId) {
        StudentImportBatch batch = requireBatch(sessionId);
        if (!"COMPLETED".equals(batch.getStatus()) && !"FAILED".equals(batch.getStatus())) {
            throw new BusinessException("该批次尚未完成导入");
        }
        return batch;
    }

    private void cleanupExpired() {
        importMapper.deleteExpiredBatches(LocalDateTime.now());
    }

    private String randomPassword() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%";
        StringBuilder builder = new StringBuilder(14);
        for (int i = 0; i < 14; i++) {
            builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return builder.toString();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static class OrgIndex {
        private List<MajorVO> majors;
        private final Map<Long, ClassVO> classesById = new HashMap<>();
        private final Map<String, GradeVO> grades = new HashMap<>();
        private final Map<String, ClassVO> classes = new HashMap<>();
    }

    private static class ParsedRow {
        private int rowNum;
        private String studentNo;
        private String realName;
        private String phone;
        private String majorName;
        private String majorCode;
        private String organizationCode;
        private String gradeName;
        private String className;
        private Long classId;
        private String status;
        private String message;
    }
}

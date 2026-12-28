package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.vo.StudentImportPreviewVO;
import com.xingong.activitymanage.system.vo.StudentImportResultVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 学生名单批量导入（预览 + 逐行事务确认）。
 */
public interface StudentImportService {

    /** 解析并校验文件，生成带有效期的预览批次（不写数据库） */
    StudentImportPreviewVO preview(MultipartFile file);

    /** 确认执行预览批次；逐行独立事务，返回批次结果 */
    StudentImportResultVO confirm(String sessionId);

    /** 查询已完成批次的结果 */
    StudentImportResultVO result(String sessionId);

    /** 下载本次成功创建账号的临时密码（仅批次创建管理员） */
    byte[] credentials(String sessionId);

    /** 下载本次失败/冲突/无效行（仅批次创建管理员） */
    byte[] failures(String sessionId);
}

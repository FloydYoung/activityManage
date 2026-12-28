package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.system.mapper.StudentImportMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 清理过期学生导入批次。
 *
 * <p>批次过期后删除批次及明细（明细 ON DELETE CASCADE），同时删除临时密码密文。
 * 不保存 Excel 原文件，因此没有额外文件清理。</p>
 */
@Component
@ConditionalOnProperty(name = "student.import.cleanup.enabled",
        havingValue = "true", matchIfMissing = true)
public class StudentImportCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(StudentImportCleanupScheduler.class);

    private final StudentImportMapper importMapper;

    public StudentImportCleanupScheduler(StudentImportMapper importMapper) {
        this.importMapper = importMapper;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void cleanupExpiredBatches() {
        int deleted = importMapper.deleteExpiredBatches(LocalDateTime.now());
        if (deleted > 0) {
            log.info("已清理 {} 个过期学生导入批次", deleted);
        }
    }
}

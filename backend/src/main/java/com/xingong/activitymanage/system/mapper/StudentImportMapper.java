package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.StudentImportBatch;
import com.xingong.activitymanage.system.entity.StudentImportRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 学生名单导入批次/明细持久化。
 */
@Mapper
public interface StudentImportMapper {

    int insertBatch(StudentImportBatch batch);

    int insertRows(@Param("rows") List<StudentImportRow> rows);

    StudentImportBatch selectBatchByNo(@Param("batchNo") String batchNo);

    List<StudentImportRow> selectRowsByBatchId(@Param("batchId") Long batchId);

    /** 原子地把 PREVIEW 批次置为 PROCESSING；返回 0 表示已确认/过期/状态不符 */
    int markProcessing(@Param("batchNo") String batchNo, @Param("now") LocalDateTime now);

    int updateRowResult(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("message") String message,
                        @Param("studentId") Long studentId,
                        @Param("userId") Long userId,
                        @Param("credentialCiphertext") String credentialCiphertext);

    int updateBatchCompleted(@Param("id") Long id,
                             @Param("successCount") int successCount,
                             @Param("skippedCount") int skippedCount,
                             @Param("failedCount") int failedCount,
                             @Param("completedAt") LocalDateTime completedAt);

    int updateBatchFailed(@Param("id") Long id,
                          @Param("errorMessage") String errorMessage,
                          @Param("completedAt") LocalDateTime completedAt);

    int markCredentialDownloaded(@Param("id") Long id, @Param("downloadedAt") LocalDateTime downloadedAt);

    int deleteExpiredBatches(@Param("now") LocalDateTime now);
}

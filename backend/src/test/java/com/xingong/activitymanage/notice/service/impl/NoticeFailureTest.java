package com.xingong.activitymanage.notice.service.impl;

import com.xingong.activitymanage.notice.entity.Notice;
import com.xingong.activitymanage.notice.mapper.NoticeMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 通知写入失败不得向业务调用方抛出异常（避免已提交的业务操作出现数据不一致）。
 */
class NoticeFailureTest {

    @Test
    void notificationOnlyAfterCommit() {
        var mapper=mock(NoticeMapper.class);
        var service=new NoticeServiceImpl(mapper);
        var manager=mock(org.springframework.transaction.PlatformTransactionManager.class);
        service.configureDelivery(manager);
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.sendAfterCommit(List.of(1L,1L),"AMENDMENT","审批","通知","ACTIVITY",1L);
            org.mockito.Mockito.verifyNoInteractions(mapper);
            org.springframework.transaction.support.TransactionSynchronizationUtils.triggerAfterCommit();
            verify(mapper,times(1)).insert(any(Notice.class));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void 单个接收人写入失败_不抛出异常() {
        NoticeMapper mapper = mock(NoticeMapper.class);
        doThrow(new RuntimeException("模拟通知表写入失败")).when(mapper).insert(any(Notice.class));
        NoticeServiceImpl service = new NoticeServiceImpl(mapper);

        assertDoesNotThrow(() -> service.sendAfterCommit(
                1L, "ACTIVITY_APPROVED", "标题", "内容", "ACTIVITY", 1L));
        verify(mapper).insert(any(Notice.class));
    }

    @Test
    void 多个接收人_前一个失败不影响后续尝试_且不抛出异常() {
        NoticeMapper mapper = mock(NoticeMapper.class);
        doThrow(new RuntimeException("模拟通知表写入失败")).when(mapper).insert(any(Notice.class));
        NoticeServiceImpl service = new NoticeServiceImpl(mapper);

        assertDoesNotThrow(() -> service.sendAfterCommit(
                List.of(1L, 2L), "ACTIVITY_CANCELLED", "标题", "内容", "ACTIVITY", 1L));
        verify(mapper, times(2)).insert(any(Notice.class));
    }
}

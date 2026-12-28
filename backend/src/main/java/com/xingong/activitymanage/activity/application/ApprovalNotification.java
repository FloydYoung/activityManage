package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.notice.service.NoticeService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.List;

@Component
public class ApprovalNotification {
    public record Message(Long id,List<Long> users,String type,String title,String content) {}
    private final NoticeService notices;
    public ApprovalNotification(NoticeService notices) { this.notices=notices; }

    @TransactionalEventListener
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void deliver(Message m) {
        for(Long user:m.users()) {
            try {
                notices.sendNow(user,m.type(),m.title(),m.content(),"ACTIVITY_APPLICATION",m.id());
            } catch(RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn("申请 {} 通知用户 {} 失败",m.id(),user,e);
            }
        }
    }
}

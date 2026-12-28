package com.xingong.activitymanage.system.alert;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AlertSchedule {
    private final AlertScanner scanner;
    public AlertSchedule(AlertScanner scanner){this.scanner=scanner;}

    @Scheduled(initialDelay=60000,fixedDelay=1800000)
    public void run(){
        try{scanner.scan(null);}
        catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(getClass()).warn("业务异常扫描未完成",ex);}
    }
}

package com.xingong.activitymanage.system.todo;

import java.time.LocalDate;

public record TodoQuery(String businessType,String todoCategory,String keyword,String priority,
                        LocalDate fromDate,LocalDate toDate,Boolean overdue,Integer pageNum,Integer pageSize) {
    int page(){return pageNum==null?1:Math.max(1,pageNum);}
    int size(){return pageSize==null?20:Math.max(1,Math.min(pageSize,100));}
}

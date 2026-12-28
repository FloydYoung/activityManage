package com.xingong.activitymanage.activity.service;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QualityTest {
    @Test void missingValuesAndFinanceIsolation(){
        var row=new HashMap<String,Object>();
        row.put("status",4);
        QualityController.evaluate(row,null,false);
        var states=(Map<?,?>)row.get("states");
        assertEquals("数据不足",states.get("学生满意度"));
        assertFalse(states.containsKey("经费执行"));
        assertNull(row.get("attendanceRate"));
        var only=new HashMap<String,Object>();
        QualityController.evaluate(only,null,true);
        assertEquals(Map.of("经费执行","数据不足"),only.get("states"));
        assertEquals("75.00",QualityController.rate(3,4).toString());
    }
}

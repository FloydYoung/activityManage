package com.xingong.activitymanage.activity.application;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.xingong.activitymanage.activity.application.AmendmentController.*;
import com.xingong.activitymanage.common.exception.BusinessException;

class AmendmentTest {
    Form sample(String text,int count,int budget){
        return new Form("活动",text,null,null,null,"教室",null,null,null,null,count,2L,List.of(),List.of(),false,List.of(),BigDecimal.valueOf(budget));
    }
    @Test void onlyLastPendingApprovalAppliesChanges(){
        assertFalse(finalApproval("DRAFT","APPROVE",0,1));
        assertFalse(finalApproval("PENDING","APPROVE",0,2));
        assertFalse(finalApproval("PENDING","RETURN",1,2));
        assertTrue(finalApproval("PENDING","APPROVE",1,2));
        assertFalse(finalApproval("APPROVED","APPROVE",1,2));
    }
    @Test void classificationAndFinance(){
        var original=sample("简介",20,100);
        assertEquals("GENERAL",classify(original,sample("新简介",20,100)));
        assertEquals("MAJOR",classify(original,sample("简介",30,100)));
        assertThrows(BusinessException.class,()->classify(original,sample("简介",20,200)));
        assertFalse(independent(7,7));
    }
}

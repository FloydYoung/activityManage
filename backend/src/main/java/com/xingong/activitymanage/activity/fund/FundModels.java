package com.xingong.activitymanage.activity.fund;

import com.xingong.activitymanage.activity.application.ApplicationForm.Budget;
import com.xingong.activitymanage.common.exception.BusinessException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class FundModels {
    public record Form(@NotNull Long activityId, @PositiveOrZero int version,
            @NotNull @Pattern(regexp="INITIAL|INCREASE|DECREASE") String kind,
            @NotNull @Pattern(regexp="ADVANCE|REIMBURSEMENT") String mode,
            @NotBlank @Size(max=500) String purpose, @NotBlank @Size(max=2000) String reason,
            @NotEmpty @Size(max=100) List<@Valid @NotNull Budget> items) {
        BigDecimal total() {
            return money(items.stream().map(Budget::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add),true);
        }
    }
    public record Decision(int version,@NotNull Long nodeId,@NotNull @Pattern(regexp="APPROVE|REJECT|RETURN") String action,
            BigDecimal amount,@Size(max=1000) String opinion) {}
    public record Payment(int version,@NotNull BigDecimal amount,@NotNull @PastOrPresent LocalDate date,
            @NotBlank @Size(max=64) String method,@NotBlank @Size(max=150) String payee,
            @NotBlank @Size(max=100) String voucher,@NotBlank @Size(max=500) String remark) {}
    static void check(boolean ok,String message) { if(!ok) throw new BusinessException(message); }
    static BigDecimal money(BigDecimal n,boolean positive) {
        check(n!=null && n.scale()>=0 && n.scale()<=2 && n.precision()-n.scale()<=16
                && n.signum()>=(positive?1:0),"金额超出范围或精度不正确");
        return n.setScale(2);
    }
    static void floor(BigDecimal amount,BigDecimal paid,BigDecimal committed) {
        check(amount.compareTo(paid.max(committed))>=0,"核定金额不能低于已拨付或已使用及待报销金额");
    }
}

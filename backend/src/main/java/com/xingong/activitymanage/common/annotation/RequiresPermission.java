package com.xingong.activitymanage.common.annotation;
import java.lang.annotation.*;

/** 只适用于自定义工作空间。与 RequiresRole 共用时内置身份仍走原校验。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {
    String[] value();
    boolean all() default true;
}

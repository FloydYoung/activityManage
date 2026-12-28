package com.xingong.activitymanage.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 角色权限校验注解：标注在方法上，要求当前用户具备指定角色之一
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresRole {

    /**
     * 允许访问的角色编码列表
     */
    String[] value();

    /** 仅活动模块显式标注的接口接受当前组织管理员，数据范围仍由活动服务校验。 */
    boolean activityAdmin() default false;

    /** 仅限财务模块和个人通知，具体动作由服务层按组织复核。 */
    boolean finance() default false;

    /** 财务专属动作只接受当前财务空间的指定组织角色。 */
    String financeRole() default "";
}

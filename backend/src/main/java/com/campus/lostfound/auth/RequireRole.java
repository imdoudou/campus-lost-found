package com.campus.lostfound.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 角色权限注解：标注在 Controller 类或方法上，限制只有指定角色可以访问。
 * 方法上的配置优先于类上的配置。不在后端做校验的权限控制是不安全的，
 * 因此所有管理端接口都必须显式声明该注解。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    /** 允许访问的角色，例如 {"ADMIN"} */
    String[] value() default {};
}

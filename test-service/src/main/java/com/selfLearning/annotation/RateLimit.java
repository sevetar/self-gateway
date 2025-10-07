package com.selfLearning.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {
    /** 在指定时间内的最大访问次数 */
    int value();

    /** 时间窗口，单位秒 */
    int time();

    /** 限流的唯一key（可选） */
    String key() default "";

    /** 是否按 IP 区分（可选） */
    boolean perIp() default false;
}
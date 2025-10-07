package com.selfLearning.aspect;

import com.selfLearning.annotation.RateLimit;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.*;

@Slf4j
@Aspect
@Component
public class RateLimitAspect {

    // 存储每个接口对应的限流计数
    private final Map<String, SemaphoreWrapper> limitMap = new ConcurrentHashMap<>();

    @Around("@annotation(com.selfLearning.annotation.RateLimit)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        RateLimit limitAnno = method.getAnnotation(RateLimit.class);

        String key = buildKey(limitAnno, method);

        SemaphoreWrapper wrapper = limitMap.computeIfAbsent(key, k ->
                new SemaphoreWrapper(limitAnno.value(), limitAnno.time()));

        boolean allowed = wrapper.tryAcquire();
        if (!allowed) {
            log.warn("接口限流触发：{}", key);
            return "Too many requests, please try again later.";
        }

        try {
            return pjp.proceed();
        } finally {
            // 不释放 permit，采用滑动窗口自动重置
        }
    }

    private String buildKey(RateLimit limit, Method method) {
        if (!limit.key().isEmpty()) return limit.key();
        return method.getDeclaringClass().getName() + "#" + method.getName();
    }

    /**
     * 限流包装器：在固定时间窗口内最多允许N次请求
     */
    private static class SemaphoreWrapper {
        private final int maxPermits;
        private final Semaphore semaphore;
        private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

        SemaphoreWrapper(int maxPermits, int seconds) {
            this.maxPermits = maxPermits;
            this.semaphore = new Semaphore(maxPermits, true);
            scheduler.scheduleAtFixedRate(() -> {
                semaphore.drainPermits();
                semaphore.release(maxPermits);
            }, seconds, seconds, TimeUnit.SECONDS);
        }

        boolean tryAcquire() {
            return semaphore.tryAcquire();
        }
    }
}
package com.linlituan.saas.scheduling;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ScheduledJobLockAspect {
    private final DistributedJobLock locks;

    public ScheduledJobLockAspect(DistributedJobLock locks) { this.locks = locks; }

    @Around("@annotation(com.linlituan.saas.scheduling.ScheduledJobLocked)")
    public Object runOnce(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        ScheduledJobLocked config = signature.getMethod().getAnnotation(ScheduledJobLocked.class);
        AtomicReference<Object> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        boolean executed = locks.tryRun(config.key(), config.leaseSeconds(), () -> {
            try { result.set(joinPoint.proceed()); }
            catch (Throwable ex) { failure.set(ex); }
        });
        if (!executed) return null;
        if (failure.get() != null) throw failure.get();
        return result.get();
    }
}

package com.linlituan.saas.security;

import com.linlituan.saas.common.RequirePermission;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class PermissionAspect {
    private final PermissionService permissions;

    public PermissionAspect(PermissionService permissions) {
        this.permissions = permissions;
    }

    @Before("@within(com.linlituan.saas.common.RequirePermission) || "
            + "@annotation(com.linlituan.saas.common.RequirePermission)")
    public void check(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        RequirePermission method = AnnotatedElementUtils.findMergedAnnotation(
                signature.getMethod(), RequirePermission.class);
        RequirePermission type = AnnotatedElementUtils.findMergedAnnotation(
                joinPoint.getTarget().getClass(), RequirePermission.class);
        RequirePermission required = method == null ? type : method;
        if (required != null) permissions.requireAny(TenantContext.require(), required.value());
    }
}

package com.linlituan.saas.security;

import jakarta.persistence.EntityManager;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Enables the tenant filter even when a controller or test calls a repository directly. */
@Aspect
@Component
public class TenantRepositoryBoundaryAspect {
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public TenantRepositoryBoundaryAspect(EntityManager entityManager, PlatformTransactionManager manager) {
        this.entityManager = entityManager;
        this.transactions = new TransactionTemplate(manager);
    }

    @Around("this(org.springframework.data.repository.Repository)")
    public Object enableTenantBoundary(ProceedingJoinPoint joinPoint) {
        TenantContext.Context context = TenantContext.optional().orElse(null);
        if (context == null || context.tenantId() == null || "PLATFORM_ADMIN".equals(context.role())) {
            return proceed(joinPoint);
        }
        return transactions.execute(status -> {
            Session session = entityManager.unwrap(Session.class);
            Filter filter = session.getEnabledFilter(TenantServiceBoundaryAspect.FILTER);
            if (filter == null) filter = session.enableFilter(TenantServiceBoundaryAspect.FILTER);
            filter.setParameter("tenantId", context.tenantId());
            return proceed(joinPoint);
        });
    }

    private static Object proceed(ProceedingJoinPoint joinPoint) {
        try { return joinPoint.proceed(); }
        catch (RuntimeException | Error ex) { throw ex; }
        catch (Throwable ex) { throw new RepositoryBoundaryFailure(ex); }
    }

    private static final class RepositoryBoundaryFailure extends RuntimeException {
        RepositoryBoundaryFailure(Throwable cause) { super(cause); }
    }
}

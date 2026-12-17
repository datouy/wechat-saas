package com.linlituan.saas.security;

import jakarta.persistence.EntityManager;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Enables the Hibernate tenant discriminator before application services issue JPQL or
 * repository reads. The aspect opens or joins a transaction so the filtered session is the
 * same session used by Spring Data. Platform administrators and background tasks bypass it.
 */
@Aspect
@Component
public class TenantServiceBoundaryAspect {
    public static final String FILTER = "tenantBoundary";
    private static final Logger log = LoggerFactory.getLogger(TenantServiceBoundaryAspect.class);
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public TenantServiceBoundaryAspect(EntityManager entityManager, PlatformTransactionManager manager) {
        this.entityManager = entityManager;
        this.transactions = new TransactionTemplate(manager);
    }

    @Around("execution(public * com.linlituan.saas..*(..)) && @within(org.springframework.stereotype.Service)")
    public Object enableTenantBoundary(ProceedingJoinPoint joinPoint) {
        TenantContext.Context context = TenantContext.optional().orElse(null);
        log.debug("Tenant boundary service={} context={}", joinPoint.getSignature().toShortString(), context);
        if (context == null || context.tenantId() == null || "PLATFORM_ADMIN".equals(context.role())) {
            return proceed(joinPoint);
        }
        return transactions.execute(status -> {
            Session session = entityManager.unwrap(Session.class);
            Filter filter = session.getEnabledFilter(FILTER);
            if (filter == null) filter = session.enableFilter(FILTER);
            filter.setParameter("tenantId", context.tenantId());
            return proceed(joinPoint);
        });
    }

    private static Object proceed(ProceedingJoinPoint joinPoint) {
        try { return joinPoint.proceed(); }
        catch (RuntimeException | Error ex) { throw ex; }
        catch (Throwable ex) { throw new ServiceBoundaryFailure(ex); }
    }

    private static final class ServiceBoundaryFailure extends RuntimeException {
        ServiceBoundaryFailure(Throwable cause) { super(cause); }
    }
}

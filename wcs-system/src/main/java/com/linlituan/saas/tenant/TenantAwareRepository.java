package com.linlituan.saas.tenant;

import com.linlituan.saas.security.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;

import java.util.Optional;

/**
 * Makes primary-key reads obey the same tenant boundary as Hibernate queries.
 * Hibernate filters do not reliably rewrite {@code EntityManager.find}, so ID reads need
 * an explicit predicate in addition to the entity-level query filter.
 */
public class TenantAwareRepository<T, ID> extends SimpleJpaRepository<T, ID> {
    private final JpaEntityInformation<T, ?> entityInformation;
    private final EntityManager entityManager;

    public TenantAwareRepository(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        this.entityInformation = entityInformation;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<T> findById(ID id) {
        TenantContext.Context context = scopedContext();
        if (context == null || !TenantScoped.class.isAssignableFrom(entityInformation.getJavaType())) {
            return super.findById(id);
        }
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = builder.createQuery(entityInformation.getJavaType());
        Root<T> root = query.from(entityInformation.getJavaType());
        query.select(root).where(
                builder.equal(root.get("id"), id),
                builder.equal(root.get("tenantId"), context.tenantId()));
        TypedQuery<T> typed = entityManager.createQuery(query).setMaxResults(1);
        return typed.getResultList().stream().findFirst();
    }

    @Override
    public T getReferenceById(ID id) {
        if (scopedContext() != null && TenantScoped.class.isAssignableFrom(entityInformation.getJavaType())
                && findById(id).isEmpty()) {
            throw new EntityNotFoundException("Entity not found in the current tenant");
        }
        return super.getReferenceById(id);
    }

    private TenantContext.Context scopedContext() {
        TenantContext.Context context = TenantContext.optional().orElse(null);
        return context == null || context.tenantId() == null || "PLATFORM_ADMIN".equals(context.role())
                ? null : context;
    }
}

package com.linlituan.saas.content;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_content_posts")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class ContentPost implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false, length = 120) private String title;
    @Column(length = 500) private String coverUrl;
    @Column(length = 300) private String summary;
    @Column(columnDefinition = "TEXT") private String contentHtml;
    @Column(columnDefinition = "TEXT") private String productIdsJson = "[]";
    @Column(nullable = false, length = 24) private String status = "DRAFT";
    private Instant publishedAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
}

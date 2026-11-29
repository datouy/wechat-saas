package com.linlituan.saas.content;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_store_banners")
@Getter @Setter @NoArgsConstructor
public class StoreBanner {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(length = 80) private String title;
    @Column(nullable = false, length = 500) private String imageUrl;
    @Column(length = 500) private String linkUrl;
    @Column(nullable = false) private Integer sortOrder = 0;
    @Column(nullable = false) private Boolean enabled = true;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}

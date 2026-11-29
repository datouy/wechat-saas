package com.linlituan.saas.service;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_service_messages")
@Getter
@Setter
@NoArgsConstructor
public class ServiceMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long conversationId;
    @Column(nullable = false, length = 24)
    private String senderType;
    private Long senderId;
    @Column(nullable = false, length = 2000)
    private String content;
    private Instant readAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

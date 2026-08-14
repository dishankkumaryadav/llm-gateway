package com.llmgateway.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Table(name = "request_logs", indexes = {
        @Index(name = "idx_api_key", columnList = "apiKey"),
        @Index(name = "idx_created_at", columnList = "createdAt"),  // Changed from timestamp to createdAt
        @Index(name = "idx_model", columnList = "model")
})
@Data
public class RequestLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String apiKey;

    @Column(length = 100)
    private String model;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(columnDefinition = "TEXT")
    private String response;

    private Integer tokensIn;
    private Integer tokensOut;
    private Long latencyMs;
    private Boolean cacheHit;
    private Integer statusCode;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
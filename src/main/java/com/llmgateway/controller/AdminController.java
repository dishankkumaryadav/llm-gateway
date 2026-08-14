package com.llmgateway.controller;

import com.llmgateway.repository.RequestLogRepository;
import com.llmgateway.service.ApiKeyService;
import com.llmgateway.service.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@Slf4j
public class AdminController {

    private final MetricsService metricsService;
    private final RequestLogRepository requestLogRepository;
    private final ApiKeyService apiKeyService;

    /**
     * Check if user has premium access
     */
    private boolean isPremium(String apiKey) {
        if (apiKey == null) {
            return false;
        }

        // Simple check - premium keys contain "premium" or "admin"
        return apiKey.contains("premium") || apiKey.contains("admin");
    }

    /**
     * Get usage statistics (premium only)
     */
    @GetMapping("/stats")
    public Mono<ResponseEntity<Object>> getStats(ServerWebExchange exchange) {
        String apiKey = exchange.getAttribute("apiKey");

        if (!isPremium(apiKey)) {
            return Mono.just(
                    ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body((Object) Map.of(
                                    "error", "Forbidden",
                                    "message", "Premium tier required for admin endpoints"
                            ))
            );
        }

        log.info("📊 Fetching usage statistics");
        return Mono.just(ResponseEntity.ok().body((Object) metricsService.getUsageStats()));
    }

    /**
     * Get recent request logs (premium only)
     */
    @GetMapping("/logs/recent")
    public Mono<ResponseEntity<Object>> getRecentLogs(
            @RequestParam(defaultValue = "10") int limit,
            ServerWebExchange exchange) {

        String apiKey = exchange.getAttribute("apiKey");

        if (!isPremium(apiKey)) {
            return Mono.just(
                    ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body((Object) Map.of(
                                    "error", "Forbidden",
                                    "message", "Premium tier required"
                            ))
            );
        }

        log.info("📋 Fetching {} recent logs", limit);

        return Mono.just(
                ResponseEntity.ok().body((Object) requestLogRepository.findAll()
                        .stream()
                        .limit(limit)
                        .toList())
        );
    }
}
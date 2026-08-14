package com.llmgateway.service;

import com.llmgateway.model.RequestLog;
import com.llmgateway.repository.RequestLogRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j  // This creates the 'log' field for logging
public class MetricsService {

    private final MeterRegistry meterRegistry;
    private final RequestLogRepository requestLogRepository;

    // Caches for metrics
    private final Map<String, Counter> counters = new ConcurrentHashMap<>();
    private final Map<String, Timer> timers = new ConcurrentHashMap<>();

    /**
     * Record request latency
     */
    public void recordLatency(String model, long latencyMs) {
        Timer timer = timers.computeIfAbsent("latency_" + model,
                key -> Timer.builder("llm.request.latency")
                        .tag("model", model)
                        .description("LLM request latency")
                        .register(meterRegistry));

        timer.record(latencyMs, TimeUnit.MILLISECONDS);
    }

    /**
     * Increment cache hit counter
     */
    public void incrementCacheHit() {
        Counter counter = counters.computeIfAbsent("cache_hit",
                key -> Counter.builder("llm.cache.hit")
                        .description("Cache hits")
                        .register(meterRegistry));
        counter.increment();
    }

    /**
     * Increment cache miss counter
     */
    public void incrementCacheMiss() {
        Counter counter = counters.computeIfAbsent("cache_miss",
                key -> Counter.builder("llm.cache.miss")
                        .description("Cache misses")
                        .register(meterRegistry));
        counter.increment();
    }

    /**
     * Increment error counter
     */
    public void incrementError(String model, String errorType) {
        Counter counter = counters.computeIfAbsent("error_" + model + "_" + errorType,
                key -> Counter.builder("llm.request.errors")
                        .tag("model", model)
                        .tag("error_type", errorType)
                        .description("LLM request errors")
                        .register(meterRegistry));
        counter.increment();
    }

    /**
     * Count tokens for a request
     */
    public void recordTokens(String model, int tokensIn, int tokensOut) {
        // Record token counts as metrics
        Counter totalTokensIn = counters.computeIfAbsent("tokens_in_total",
                key -> Counter.builder("llm.tokens.in")
                        .description("Total input tokens")
                        .register(meterRegistry));
        totalTokensIn.increment(tokensIn);

        Counter totalTokensOut = counters.computeIfAbsent("tokens_out_total",
                key -> Counter.builder("llm.tokens.out")
                        .description("Total output tokens")
                        .register(meterRegistry));
        totalTokensOut.increment(tokensOut);
    }

    /**
     * Log request to database (async)
     */
    @Async
    public void logRequest(String apiKey, String model, String prompt,
                           String response, long latencyMs, boolean cacheHit,
                           int statusCode) {
        try {
            RequestLog requestLog = new RequestLog();  // Renamed variable to avoid confusion
            requestLog.setApiKey(apiKey);
            requestLog.setModel(model);
            requestLog.setPrompt(truncate(prompt, 1000));  // Truncate to avoid huge DB entries
            requestLog.setResponse(truncate(response, 2000));
            requestLog.setLatencyMs(latencyMs);
            requestLog.setCacheHit(cacheHit);
            requestLog.setStatusCode(statusCode);
            requestLog.setTokensIn(estimateTokens(prompt));
            requestLog.setTokensOut(estimateTokens(response));

            requestLogRepository.save(requestLog);
            log.debug("Request logged to database");  // Use log (from @Slf4j)
        } catch (Exception e) {
            log.error("Failed to log request: {}", e.getMessage());  // Use log (from @Slf4j)
        }
    }

    /**
     * Get usage statistics
     */
    public Map<String, Object> getUsageStats() {
        Long totalRequests = requestLogRepository.countTotalRequests();
        Long cacheHits = requestLogRepository.countCacheHits();

        double cacheHitRate = totalRequests > 0 ?
                (double) cacheHits / totalRequests * 100 : 0;

        return Map.of(
                "total_requests", totalRequests != null ? totalRequests : 0,
                "cache_hits", cacheHits != null ? cacheHits : 0,
                "cache_hit_rate", String.format("%.2f%%", cacheHitRate)
        );
    }

    /**
     * Estimate tokens (rough approximation: ~4 chars per token)
     */
    private int estimateTokens(String text) {
        return text != null ? text.length() / 4 : 0;
    }

    /**
     * Truncate string to max length
     */
    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";
    }
}
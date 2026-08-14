package com.llmgateway.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheService {

    // IMPORTANT: Type must be String, String to match RedisConfig
    private final ReactiveRedisTemplate<String, String> redisTemplate;

    private static final String CACHE_PREFIX = "llm_cache:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);

    /**
     * Get cached response for a given key
     * Returns Mono.empty() if not found (cache miss)
     */
    public Mono<String> getCachedResponse(String cacheKey) {
        String fullKey = CACHE_PREFIX + cacheKey;

        return redisTemplate.opsForValue()
                .get(fullKey)
                .doOnSuccess(response -> {
                    if (response != null) {
                        log.info("✅ Cache HIT for key: {}", truncate(cacheKey));
                    } else {
                        log.info("❌ Cache MISS for key: {}", truncate(cacheKey));
                    }
                })
                .onErrorResume(error -> {
                    log.error("❌ Redis error while getting cache: {}", error.getMessage());
                    return Mono.empty();  // Return empty on error (cache miss)
                });
    }

    /**
     * Store response in cache
     * Returns true if successful
     */
    public Mono<Boolean> cacheResponse(String cacheKey, String response) {
        String fullKey = CACHE_PREFIX + cacheKey;

        return redisTemplate.opsForValue()
                .set(fullKey, response, CACHE_TTL)
                .doOnSuccess(success -> {
                    if (Boolean.TRUE.equals(success)) {
                        log.info("💾 Cached response for key: {}", truncate(cacheKey));
                    }
                })
                .onErrorResume(error -> {
                    log.error("❌ Failed to cache response: {}", error.getMessage());
                    return Mono.just(false);  // Return false on error
                });
    }

    /**
     * Clear all cached responses
     * Useful for maintenance or when models are updated
     */
    public Mono<Long> clearCache() {
        return redisTemplate.keys(CACHE_PREFIX + "*")
                .flatMap(key -> redisTemplate.delete(key))
                .count()
                .doOnSuccess(count -> log.info("🗑️ Cleared {} cached entries", count))
                .onErrorResume(error -> {
                    log.error("❌ Failed to clear cache: {}", error.getMessage());
                    return Mono.just(0L);
                });
    }

    /**
     * Helper method to truncate long keys for logging
     */
    private String truncate(String text) {
        if (text == null) {
            return "null";
        }
        return text.length() > 50 ? text.substring(0, 47) + "..." : text;
    }
}
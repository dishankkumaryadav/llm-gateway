package com.llmgateway.service;

import io.github.bucket4j.Bandwidth; //Defines rate limit capacity and refill rate
import io.github.bucket4j.Bucket; //Token bucket implementation for rate limiting
import io.github.bucket4j.Refill; //Defines how tokens are replenished over time
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap; //Thread-safe map for storing buckets

@Service
@Slf4j
public class RateLimiterService {

    //    Stores rate limit buckets for each API key
    //    Thread-safe for concurrent requests
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    //Maximum 10 requests per minute per API key
    private static final int REQUESTS_PER_MINUTE = 10;

    private static final int BURST_CAPACITY = 15;

    public boolean tryConsume(String apiKey) {
        Bucket bucket = buckets.computeIfAbsent(apiKey, this::createNewBucket);
        boolean allowed = bucket.tryConsume(1);
        if (!allowed) {
            log.warn(" Rate limit exceeded for API key: {}", maskApiKey(apiKey));
        } else {
            long remaining = bucket.getAvailableTokens();
            log.debug(" Request allowed for {} - {} tokens remaining",
                    maskApiKey(apiKey), remaining);
        }
        return allowed;
    }

    public long getRemainingTokens(String apiKey) {
        Bucket bucket = buckets.get(apiKey);
        return bucket != null ? bucket.getAvailableTokens() : BURST_CAPACITY;
    }

    private Bucket createNewBucket(String apiKey) {
        // Token bucket: fills at rate of 10 tokens per minute
        Bandwidth limit = Bandwidth.classic(
                BURST_CAPACITY,
                Refill.intervally(REQUESTS_PER_MINUTE, Duration.ofMinutes(1))
        );

        Bucket bucket = Bucket.builder()
                .addLimit(limit)
                .build();

        log.info(" Created new rate limit bucket for API key: {}", maskApiKey(apiKey));
        return bucket;
    }

    public void resetLimit(String apiKey) {
        buckets.remove(apiKey);
        log.info("🔄 Reset rate limit for API key: {}", maskApiKey(apiKey));
    }

    private String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.length() < 8) {
            return "****";
        }
        return "****" + apiKey.substring(apiKey.length() - 4);
    }
}

//    Initial: 15 tokens available
//    ↓
//    Request 1: Consumes 1 token → 14 remaining
//    Request 2: Consumes 1 token → 13 remaining
//...
//    Request 15: Consumes 1 token → 0 remaining
//    Request 16:  Rate limited (no tokens)
//    ↓
//    After 1 minute: 10 tokens added (refill)
//    ↓
//    Requests resume
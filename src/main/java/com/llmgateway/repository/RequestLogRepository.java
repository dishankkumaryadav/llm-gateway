package com.llmgateway.repository;

import com.llmgateway.model.RequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface RequestLogRepository extends JpaRepository<RequestLog, Long> {

    // Get recent logs for an API key
    List<RequestLog> findByApiKeyOrderByCreatedAtDesc(String apiKey);

    // Get logs after a specific time
    List<RequestLog> findByCreatedAtAfter(LocalDateTime timestamp);

    // Get logs for a specific model
    List<RequestLog> findByModelOrderByCreatedAtDesc(String model);

    // Get cache hit rate
    @Query("SELECT COUNT(r) FROM RequestLog r WHERE r.cacheHit = true")
    Long countCacheHits();

    @Query("SELECT COUNT(r) FROM RequestLog r")
    Long countTotalRequests();

    // Get average latency per model
    @Query("SELECT r.model, AVG(r.latencyMs), COUNT(r) FROM RequestLog r GROUP BY r.model")
    List<Object[]> getAverageLatencyByModel();

    // Get requests per day
    @Query("SELECT FUNCTION('DATE', r.createdAt), COUNT(r) FROM RequestLog r GROUP BY FUNCTION('DATE', r.createdAt)")
    List<Object[]> getRequestsPerDay();

    // Get top users by request count
    @Query("SELECT r.apiKey, COUNT(r) FROM RequestLog r WHERE r.createdAt > :since GROUP BY r.apiKey ORDER BY COUNT(r) DESC")
    List<Object[]> getTopUsers(@Param("since") LocalDateTime since);
}
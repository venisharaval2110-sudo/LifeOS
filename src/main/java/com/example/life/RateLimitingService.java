package com.example.life;

import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpServletRequest;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Thread-safe In-Memory Sliding Window Rate Limiter.
 * Protects critical endpoints (e.g. password reset, vault unlock, authentication)
 * from brute-force guessing and automated credential stuffing.
 */
@Service
public class RateLimitingService {

    private final ConcurrentHashMap<String, ConcurrentLinkedDeque<Long>> requestCounts = new ConcurrentHashMap<>();

    /**
     * Attempts to acquire an execution permit under the given rate limit.
     *
     * @param key identifier for the caller and action (e.g., "reset:192.168.1.1")
     * @param maxRequests maximum allowed requests within the time window
     * @param windowSeconds time window in seconds
     * @return true if permitted, false if rate limit is exceeded
     */
    public boolean tryAcquire(String key, int maxRequests, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowStart = now - (windowSeconds * 1000L);

        ConcurrentLinkedDeque<Long> timestamps = requestCounts.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());

        // Evict expired timestamps
        while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
            timestamps.pollFirst();
        }

        synchronized (timestamps) {
            // Re-verify after lock acquisition
            while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
                timestamps.pollFirst();
            }

            if (timestamps.size() >= maxRequests) {
                return false;
            }

            timestamps.addLast(now);
            return true;
        }
    }

    /**
     * Clears rate limiting records for a specific key upon successful validation.
     */
    public void reset(String key) {
        requestCounts.remove(key);
    }

    /**
     * Extracts reliable client IP address considering proxy forwarding headers.
     */
    public static String getClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }
}

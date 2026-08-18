package com.example.ratelimiter.service;

import com.example.ratelimiter.dto.RateLimitConfigDto;
import com.example.ratelimiter.dto.RateLimitStatusResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Set;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;

@Service
public class RateLimiterService {

    private static final Logger logger = LoggerFactory.getLogger(RateLimiterService.class);

    private final RedisTemplate<String, String> redisTemplate;
    private final RedisScript<Long> rateLimiterScript;

    private static final String CONFIG_HASH = "rate-limit-configs";
    private static final int DEFAULT_LIMIT = 10;
    private static final int DEFAULT_WINDOW_MS = 60000;

    public RateLimiterService(RedisTemplate<String, String> redisTemplate, RedisScript<Long> rateLimiterScript) {
        this.redisTemplate = redisTemplate;
        this.rateLimiterScript = rateLimiterScript;
    }

    public void configureLimit(RateLimitConfigDto config) {
        redisTemplate.opsForHash().put(CONFIG_HASH, config.getApiKey(), String.valueOf(config.getRequestsPerMinute()));
    }

    public boolean isAllowed(String apiKey) {
        try {
            int limit = getLimitForApiKey(apiKey);
            long currentTime = System.currentTimeMillis();

            Long result = redisTemplate.execute(
                    rateLimiterScript,
                    Collections.singletonList(apiKey),
                    String.valueOf(currentTime),
                    String.valueOf(DEFAULT_WINDOW_MS),
                    String.valueOf(limit)
            );

            return result != null && result == 1L;
        } catch (Exception e) {
            logger.error("Error executing rate limiter script, failing open", e);
            // Failing open to not block requests if Redis is down
            return true;
        }
    }

    public int getLimitForApiKey(String apiKey) {
        Object configValue = redisTemplate.opsForHash().get(CONFIG_HASH, apiKey);
        if (configValue != null) {
            try {
                return Integer.parseInt(configValue.toString());
            } catch (NumberFormatException e) {
                logger.warn("Invalid limit configured for apiKey: {}", apiKey);
            }
        }
        return DEFAULT_LIMIT;
    }

    public RateLimitStatusResponse getStatus(String apiKey) {
        int limit = getLimitForApiKey(apiKey);
        long currentTime = System.currentTimeMillis();
        long windowStart = currentTime - DEFAULT_WINDOW_MS;

        Long count = null;
        try {
            count = redisTemplate.opsForZSet().count(apiKey, windowStart, currentTime);
        } catch (Exception e) {
             logger.error("Error getting count", e);
        }
        
        int remaining = limit;
        if (count != null) {
            remaining = Math.max(0, limit - count.intValue());
        }

        Set<TypedTuple<String>> oldestEntries = null;
        try {
            oldestEntries = redisTemplate.opsForZSet().rangeWithScores(apiKey, 0, 0);
        } catch (Exception e) {
             logger.error("Error getting oldest entries", e);
        }
        
        long resetTime = currentTime;
        if (oldestEntries != null && !oldestEntries.isEmpty()) {
            Double score = oldestEntries.iterator().next().getScore();
            if (score != null) {
                // The oldest entry expires after windowSize
                resetTime = score.longValue() + DEFAULT_WINDOW_MS;
                if (resetTime < currentTime) {
                    resetTime = currentTime;
                }
            }
        }
        return new RateLimitStatusResponse(limit, remaining, resetTime);
    }

    public void resetLimit(String apiKey) {
        redisTemplate.delete(apiKey);
    }
}

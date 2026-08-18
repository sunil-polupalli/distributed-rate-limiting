package com.example.ratelimiter.controller;

import com.example.ratelimiter.dto.RateLimitConfigDto;
import com.example.ratelimiter.dto.RateLimitStatusResponse;
import com.example.ratelimiter.service.RateLimiterService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class RateLimiterController {

    private final RateLimiterService rateLimiterService;

    public RateLimiterController(RateLimiterService rateLimiterService) {
        this.rateLimiterService = rateLimiterService;
    }

    @PostMapping("/data")
    public ResponseEntity<String> processData(@RequestHeader(value = "X-API-Key", required = false) String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Missing X-API-Key header");
        }

        boolean allowed = rateLimiterService.isAllowed(apiKey);
        RateLimitStatusResponse status = rateLimiterService.getStatus(apiKey);

        HttpHeaders headers = new HttpHeaders();
        headers.add("X-RateLimit-Limit", String.valueOf(status.getLimit()));
        headers.add("X-RateLimit-Remaining", String.valueOf(status.getRemaining()));
        headers.add("X-RateLimit-Reset", String.valueOf(status.getReset()));

        if (allowed) {
            return ResponseEntity.ok().headers(headers).body("Data processed successfully");
        } else {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).headers(headers).body("Too Many Requests");
        }
    }

    @PostMapping("/rate-limit/configure")
    public ResponseEntity<String> configureRateLimit(@RequestBody RateLimitConfigDto config) {
        rateLimiterService.configureLimit(config);
        return ResponseEntity.ok("Rate limit configured successfully");
    }

    @GetMapping("/rate-limit/status/{apiKey}")
    public ResponseEntity<RateLimitStatusResponse> getStatus(@PathVariable String apiKey) {
        RateLimitStatusResponse status = rateLimiterService.getStatus(apiKey);
        return ResponseEntity.ok(status);
    }

    @DeleteMapping("/rate-limit/reset/{apiKey}")
    public ResponseEntity<String> resetLimit(@PathVariable String apiKey) {
        rateLimiterService.resetLimit(apiKey);
        return ResponseEntity.ok("Rate limit reset successfully");
    }
}

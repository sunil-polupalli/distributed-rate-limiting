package com.example.ratelimiter.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitStatusResponse {
    private int limit;
    private int remaining;
    private long reset;
}

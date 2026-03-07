package com.urlshortener.shortener.security;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urlshortener.shortener.dto.ErrorResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    @Value("${app.rate-limit.requests-per-minute:30}")
    private int requestsPerMinute;

    private final ObjectMapper objectMapper;

    // IP → queue of request timestamps (milliseconds) within the last 60s
    private final Map<String, Deque<Long>> requestLog = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        // Only rate-limit POST /api/urls (the create endpoint)
        boolean isCreateRequest = "/api/urls".equals(request.getRequestURI())
                && "POST".equalsIgnoreCase(request.getMethod());

        if (isCreateRequest) {
            String ip = resolveClientIp(request);
            if (!isAllowed(ip)) {
                log.warn("Rate limit exceeded for IP {}", ip);
                response.setStatus(429);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(
                        response.getOutputStream(),
                        new ErrorResponse(429, "Too many requests — please slow down."));
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isAllowed(String ip) {
        long now         = Instant.now().toEpochMilli();
        long windowStart = now - 60_000L;

        requestLog.compute(ip, (key, deque) -> {
            if (deque == null) deque = new ArrayDeque<>();
            // Drop timestamps outside the 60-second window
            while (!deque.isEmpty() && deque.peekFirst() < windowStart) {
                deque.pollFirst();
            }
            deque.addLast(now);
            return deque;
        });

        return requestLog.get(ip).size() <= requestsPerMinute;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        return (xff != null && !xff.isBlank())
                ? xff.split(",")[0].trim()
                : request.getRemoteAddr();
    }
}
package com.urlshortener.shortener.security;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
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
import lombok.extern.slf4j.Slf4j;

/**
 * Per-client sliding-window rate limit on {@code POST /api/urls}.
 *
 * <p>The client is the remote address. {@code X-Forwarded-For} is used only when
 * {@code app.rate-limit.trust-forwarded-for=true}, i.e. when the app runs behind a proxy that
 * sets the header; otherwise any client could pick a new "IP" per request and never be limited.
 * Only allowed requests are recorded, and the check and the update happen atomically per client.
 */
@Slf4j
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    static final long WINDOW_MS = 60_000L;

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final int requestsPerMinute;
    private final boolean trustForwardedFor;

    // client → timestamps (ms) of its allowed requests within the last window
    private final Map<String, Deque<Long>> requestLog = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitFilter(ObjectMapper objectMapper,
                           @Value("${app.rate-limit.requests-per-minute:30}") int requestsPerMinute,
                           @Value("${app.rate-limit.trust-forwarded-for:false}") boolean trustForwardedFor) {
        this(objectMapper, Clock.systemUTC(), requestsPerMinute, trustForwardedFor);
    }

    RateLimitFilter(ObjectMapper objectMapper, Clock clock, int requestsPerMinute, boolean trustForwardedFor) {
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.requestsPerMinute = requestsPerMinute;
        this.trustForwardedFor = trustForwardedFor;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        // Only the create endpoint is limited
        boolean isCreateRequest = "/api/urls".equals(request.getRequestURI())
                && "POST".equalsIgnoreCase(request.getMethod());

        if (isCreateRequest) {
            String client = resolveClient(request);
            if (!tryAcquire(client)) {
                log.warn("Rate limit exceeded for {}", client);
                response.setStatus(429);
                response.setHeader("Retry-After", "60");
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(
                        response.getOutputStream(),
                        new ErrorResponse(429, "Too many requests — please slow down."));
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /** Records the request and returns true if the client is under its limit. */
    boolean tryAcquire(String client) {
        long now = clock.millis();
        long windowStart = now - WINDOW_MS;
        boolean[] allowed = new boolean[1];

        requestLog.compute(client, (key, deque) -> {
            if (deque == null) {
                deque = new ArrayDeque<>();
            }
            while (!deque.isEmpty() && deque.peekFirst() <= windowStart) {
                deque.pollFirst();
            }
            allowed[0] = deque.size() < requestsPerMinute;
            if (allowed[0]) {
                deque.addLast(now);
            }
            // Returning null removes idle clients, so the map doesn't grow forever
            return deque.isEmpty() ? null : deque;
        });
        return allowed[0];
    }

    String resolveClient(HttpServletRequest request) {
        if (trustForwardedFor) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                return xff.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }
}

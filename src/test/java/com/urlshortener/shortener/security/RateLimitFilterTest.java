package com.urlshortener.shortener.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

class RateLimitFilterTest {

    private static final int LIMIT = 3;

    private MutableClock clock;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        filter = new RateLimitFilter(new ObjectMapper().findAndRegisterModules(), clock, LIMIT, false);
    }

    private MockHttpServletResponse create(String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/urls");
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void allowsRequestsUpToTheLimitThenReturns429() throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            assertThat(create("10.0.0.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse blocked = create("10.0.0.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blocked.getContentAsString()).contains("Too many requests");
    }

    @Test
    void clientsAreLimitedIndependently() throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            create("10.0.0.1");
        }
        assertThat(create("10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(create("10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void windowSlides() throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            create("10.0.0.1");
        }
        assertThat(create("10.0.0.1").getStatus()).isEqualTo(429);

        clock.advance(Duration.ofSeconds(60));
        assertThat(create("10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void rejectedRequestsDoNotExtendTheBlock() throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            create("10.0.0.1");
        }
        clock.advance(Duration.ofSeconds(30));
        for (int i = 0; i < 10; i++) {
            assertThat(create("10.0.0.1").getStatus()).isEqualTo(429);
        }
        // 60 s after the first allowed requests the client is free again,
        // even though it kept trying during the window.
        clock.advance(Duration.ofSeconds(30));
        assertThat(create("10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void spoofedForwardedForIsIgnoredByDefault() throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            create("10.0.0.1");
        }
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/urls");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    void forwardedForIsUsedWhenTrusted() {
        RateLimitFilter behindProxy = new RateLimitFilter(new ObjectMapper().findAndRegisterModules(), clock, LIMIT, true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/urls");
        request.setRemoteAddr("172.18.0.5");
        request.addHeader("X-Forwarded-For", "198.51.100.7, 172.18.0.5");

        assertThat(behindProxy.resolveClient(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void otherEndpointsAreNotLimited() throws Exception {
        for (int i = 0; i < LIMIT * 3; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/abc123");
            request.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}

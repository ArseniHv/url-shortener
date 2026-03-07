package com.urlshortener.shortener.integration;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.urlshortener.shortener.dto.CreateUrlRequest;
import com.urlshortener.shortener.dto.UrlResponse;
import com.urlshortener.shortener.dto.UrlStatsResponse;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class UrlIntegrationIT {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("shortener")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("app.admin-api-key",          () -> "test-key");
        registry.add("app.base-url",               () -> "http://localhost");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled",      () -> "true");
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    private String base() {
        return "http://localhost:" + port;
    }

    private HttpHeaders adminHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-API-Key", "test-key");
        return headers;
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    @Test
    void createShortUrl_validRequest_returns201() {
        var request = new CreateUrlRequest("https://www.example.com", null, null);

        ResponseEntity<UrlResponse> response = restTemplate.postForEntity(
                base() + "/api/urls", request, UrlResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().shortCode()).isNotBlank();
        assertThat(response.getBody().originalUrl()).isEqualTo("https://www.example.com");
    }

    @Test
    void createShortUrl_invalidUrl_returns422() {
        var request = new CreateUrlRequest("not-a-valid-url", null, null);

        ResponseEntity<String> response = restTemplate.postForEntity(
                base() + "/api/urls", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void createShortUrl_duplicateAlias_returns409() {
        var request = new CreateUrlRequest("https://www.example.com", "dup-alias", null);
        restTemplate.postForEntity(base() + "/api/urls", request, UrlResponse.class);

        // Second request with same alias
        ResponseEntity<String> response = restTemplate.postForEntity(
                base() + "/api/urls", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void redirect_validCode_returns302() {
        // Create first
        var request = new CreateUrlRequest("https://www.example.com", "redir-test", null);
        restTemplate.postForEntity(base() + "/api/urls", request, UrlResponse.class);

        // TestRestTemplate does NOT follow redirects by default when using exchange
        ResponseEntity<Void> response = restTemplate.exchange(
                base() + "/redir-test",
                HttpMethod.GET,
                HttpEntity.EMPTY,
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).isNotNull();
        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("https://www.example.com");
    }

    @Test
    void redirect_unknownCode_returns404() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                base() + "/totally-unknown-xyz", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void getStats_withValidApiKey_returnsStats() {
        // Create
        var request = new CreateUrlRequest("https://www.stats-test.com", "stats-alias", null);
        restTemplate.postForEntity(base() + "/api/urls", request, UrlResponse.class);

        // Fetch stats
        ResponseEntity<UrlStatsResponse> response = restTemplate.exchange(
                base() + "/api/urls/stats-alias/stats",
                HttpMethod.GET,
                new HttpEntity<>(adminHeaders()),
                UrlStatsResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().shortCode()).isEqualTo("stats-alias");
        assertThat(response.getBody().originalUrl()).isEqualTo("https://www.stats-test.com");
    }

    @Test
    void getStats_withoutApiKey_returns401() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                base() + "/api/urls/any-code/stats", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void deleteShortUrl_withValidApiKey_returns204() {
        // Create
        var request = new CreateUrlRequest("https://www.delete-test.com", "del-alias", null);
        restTemplate.postForEntity(base() + "/api/urls", request, UrlResponse.class);

        // Delete
        ResponseEntity<Void> response = restTemplate.exchange(
                base() + "/api/urls/del-alias",
                HttpMethod.DELETE,
                new HttpEntity<>(adminHeaders()),
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
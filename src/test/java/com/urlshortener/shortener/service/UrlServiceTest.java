package com.urlshortener.shortener.service;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.urlshortener.shortener.config.AppProperties;
import com.urlshortener.shortener.dto.CreateUrlRequest;
import com.urlshortener.shortener.dto.UrlResponse;
import com.urlshortener.shortener.dto.UrlStatsResponse;
import com.urlshortener.shortener.exception.AliasAlreadyExistsException;
import com.urlshortener.shortener.exception.ShortCodeExpiredException;
import com.urlshortener.shortener.exception.ShortCodeNotFoundException;
import com.urlshortener.shortener.model.ShortUrl;
import com.urlshortener.shortener.repository.ShortUrlRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UrlServiceTest {

    @Mock private ShortUrlRepository repository;
    @Mock private AppProperties appProperties;
    @InjectMocks private UrlService urlService;

    @BeforeEach
    void setUp() {
        when(appProperties.getBaseUrl()).thenReturn("http://localhost:8080");
    }

    // ── createShortUrl ────────────────────────────────────────────────────────

    @Test
    void createShortUrl_withCustomAlias_savesAndReturnsResponse() {
        var request = new CreateUrlRequest("https://example.com", "my-alias", null);
        when(repository.existsByShortCode("my-alias")).thenReturn(false);

        ShortUrl saved = buildShortUrl(1L, "my-alias", "https://example.com", null);
        when(repository.save(any())).thenReturn(saved);
        when(repository.findByShortCode("my-alias")).thenReturn(Optional.of(saved));

        UrlResponse result = urlService.createShortUrl(request);

        assertThat(result.shortCode()).isEqualTo("my-alias");
        assertThat(result.shortUrl()).isEqualTo("http://localhost:8080/my-alias");
        assertThat(result.originalUrl()).isEqualTo("https://example.com");
        verify(repository, atLeastOnce()).save(any(ShortUrl.class));
    }

    @Test
    void createShortUrl_aliasTaken_throwsAliasAlreadyExistsException() {
        var request = new CreateUrlRequest("https://example.com", "taken", null);
        when(repository.existsByShortCode("taken")).thenReturn(true);

        assertThatThrownBy(() -> urlService.createShortUrl(request))
                .isInstanceOf(AliasAlreadyExistsException.class)
                .hasMessageContaining("taken");
    }

    @Test
    void createShortUrl_noAlias_generatesBase62ShortCode() {
        var request = new CreateUrlRequest("https://example.com", null, null);

        ShortUrl placeholder = buildShortUrl(10L, "__placeholder__", "https://example.com", null);
        ShortUrl finalEntity = buildShortUrl(10L, "A", "https://example.com", null);

        when(repository.save(any())).thenReturn(placeholder).thenReturn(finalEntity);
        when(repository.findByShortCode(any())).thenReturn(Optional.of(finalEntity));

        UrlResponse result = urlService.createShortUrl(request);

        assertThat(result.shortCode()).isNotBlank();
        verify(repository, times(2)).save(any(ShortUrl.class));
    }

    // ── resolveShortCode ──────────────────────────────────────────────────────

    @Test
    void resolveShortCode_validCode_returnsShortUrl() {
        ShortUrl url = buildShortUrl(1L, "abc", "https://example.com", null);
        when(repository.findByShortCode("abc")).thenReturn(Optional.of(url));

        ShortUrl result = urlService.resolveShortCode("abc");

        assertThat(result.getShortCode()).isEqualTo("abc");
        assertThat(result.getOriginalUrl()).isEqualTo("https://example.com");
    }

    @Test
    void resolveShortCode_notFound_throwsShortCodeNotFoundException() {
        when(repository.findByShortCode("xyz")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.resolveShortCode("xyz"))
                .isInstanceOf(ShortCodeNotFoundException.class)
                .hasMessageContaining("xyz");
    }

    @Test
    void resolveShortCode_expired_throwsShortCodeExpiredException() {
        ShortUrl url = buildShortUrl(1L, "old", "https://example.com",
                Instant.now().minusSeconds(3600));
        when(repository.findByShortCode("old")).thenReturn(Optional.of(url));

        assertThatThrownBy(() -> urlService.resolveShortCode("old"))
                .isInstanceOf(ShortCodeExpiredException.class)
                .hasMessageContaining("old");
    }

    // ── getStats ──────────────────────────────────────────────────────────────

    @Test
    void getStats_validCode_returnsStatsResponse() {
        ShortUrl url = buildShortUrl(1L, "abc", "https://example.com", null);
        url.setClickCount(42L);
        url.setLastAccessedAt(Instant.now());
        when(repository.findByShortCode("abc")).thenReturn(Optional.of(url));

        UrlStatsResponse stats = urlService.getStats("abc");

        assertThat(stats.shortCode()).isEqualTo("abc");
        assertThat(stats.clickCount()).isEqualTo(42L);
    }

    @Test
    void getStats_notFound_throwsShortCodeNotFoundException() {
        when(repository.findByShortCode("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.getStats("nope"))
                .isInstanceOf(ShortCodeNotFoundException.class);
    }

    // ── deleteShortUrl ────────────────────────────────────────────────────────

    @Test
    void deleteShortUrl_validCode_deletesEntity() {
        ShortUrl url = buildShortUrl(1L, "abc", "https://example.com", null);
        when(repository.findByShortCode("abc")).thenReturn(Optional.of(url));

        urlService.deleteShortUrl("abc");

        verify(repository).delete(url);
    }

    @Test
    void deleteShortUrl_notFound_throwsShortCodeNotFoundException() {
        when(repository.findByShortCode("gone")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.deleteShortUrl("gone"))
                .isInstanceOf(ShortCodeNotFoundException.class);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private ShortUrl buildShortUrl(Long id, String shortCode,
                                   String originalUrl, Instant expiresAt) {
        ShortUrl url = new ShortUrl();
        url.setId(id);
        url.setShortCode(shortCode);
        url.setOriginalUrl(originalUrl);
        url.setCreatedAt(Instant.now());
        url.setExpiresAt(expiresAt);
        url.setClickCount(0L);
        return url;
    }
}
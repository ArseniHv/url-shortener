package com.urlshortener.shortener.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.urlshortener.shortener.config.AppProperties;
import com.urlshortener.shortener.dto.CreateUrlRequest;
import com.urlshortener.shortener.dto.UrlResponse;
import com.urlshortener.shortener.dto.UrlStatsResponse;
import com.urlshortener.shortener.exception.AliasAlreadyExistsException;
import com.urlshortener.shortener.exception.ShortCodeExpiredException;
import com.urlshortener.shortener.exception.ShortCodeNotFoundException;
import com.urlshortener.shortener.model.ShortUrl;
import com.urlshortener.shortener.repository.ShortUrlRepository;
import com.urlshortener.shortener.util.Base62Encoder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class UrlService {

    private final ShortUrlRepository repository;
    private final AppProperties appProperties;

    @Transactional
    public UrlResponse createShortUrl(CreateUrlRequest request) {
        String shortCode;

        if (request.customAlias() != null && !request.customAlias().isBlank()) {
            // Custom alias path
            if (repository.existsByShortCode(request.customAlias())) {
                throw new AliasAlreadyExistsException(request.customAlias());
            }
            shortCode = request.customAlias();
            ShortUrl entity = buildEntity(shortCode, request);
            repository.save(entity);
            log.info("Created short URL with custom alias '{}' -> {}",
                    shortCode, request.originalUrl());
        } else {
            // Auto-generate: insert with placeholder, use DB-assigned ID for Base62
            ShortUrl entity = buildEntity("__placeholder__", request);
            entity = repository.save(entity);
            shortCode = Base62Encoder.encode(entity.getId());
            entity.setShortCode(shortCode);
            repository.save(entity);
            log.info("Created short URL '{}' -> {}", shortCode, request.originalUrl());
        }

        return toUrlResponse(repository.findByShortCode(shortCode).orElseThrow());
    }

    @Transactional(readOnly = true)
    public ShortUrl resolveShortCode(String shortCode) {
        ShortUrl url = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortCodeNotFoundException(shortCode));
        if (url.isExpired()) {
            throw new ShortCodeExpiredException(shortCode);
        }
        return url;
    }

    @Transactional
    public void recordClick(String shortCode) {
        repository.incrementClickCount(shortCode);
    }

    @Transactional(readOnly = true)
    public UrlResponse getUrlInfo(String shortCode) {
        ShortUrl url = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortCodeNotFoundException(shortCode));
        return toUrlResponse(url);
    }

    @Transactional(readOnly = true)
    public UrlStatsResponse getStats(String shortCode) {
        ShortUrl url = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortCodeNotFoundException(shortCode));
        return new UrlStatsResponse(
                url.getShortCode(),
                url.getOriginalUrl(),
                url.getClickCount(),
                url.getCreatedAt(),
                url.getLastAccessedAt(),
                url.getExpiresAt()
        );
    }

    @Transactional
    public void deleteShortUrl(String shortCode) {
        ShortUrl url = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortCodeNotFoundException(shortCode));
        repository.delete(url);
        log.info("Deleted short URL '{}'", shortCode);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private ShortUrl buildEntity(String shortCode, CreateUrlRequest request) {
        ShortUrl entity = new ShortUrl();
        entity.setShortCode(shortCode);
        entity.setOriginalUrl(request.originalUrl());
        entity.setExpiresAt(request.expiresAt());
        return entity;
    }

    private UrlResponse toUrlResponse(ShortUrl url) {
        String shortUrl = appProperties.getBaseUrl() + "/" + url.getShortCode();
        return new UrlResponse(
                url.getShortCode(),
                shortUrl,
                url.getOriginalUrl(),
                url.getCreatedAt(),
                url.getExpiresAt()
        );
    }
}
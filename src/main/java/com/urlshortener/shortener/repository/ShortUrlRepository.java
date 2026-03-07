package com.urlshortener.shortener.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.urlshortener.shortener.model.ShortUrl;

public interface ShortUrlRepository extends JpaRepository<ShortUrl, Long> {

    Optional<ShortUrl> findByShortCode(String shortCode);

    boolean existsByShortCode(String shortCode);

    @Modifying
    @Query("""
        UPDATE ShortUrl u
        SET u.clickCount = u.clickCount + 1,
            u.lastAccessedAt = CURRENT_TIMESTAMP
        WHERE u.shortCode = :shortCode
    """)
    void incrementClickCount(@Param("shortCode") String shortCode);
}
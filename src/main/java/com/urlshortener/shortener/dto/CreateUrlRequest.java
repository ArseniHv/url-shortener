package com.urlshortener.shortener.dto;

import java.time.Instant;

import org.hibernate.validator.constraints.URL;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUrlRequest(

    @NotBlank(message = "originalUrl must not be blank")
    @URL(message = "originalUrl must be a valid URL")
    @Size(max = 2048, message = "originalUrl must not exceed 2048 characters")
    String originalUrl,

    @Pattern(
        regexp = "^[a-zA-Z0-9-]{3,20}$",
        message = "customAlias must be 3-20 alphanumeric characters or hyphens"
    )
    String customAlias,

    Instant expiresAt
) {}
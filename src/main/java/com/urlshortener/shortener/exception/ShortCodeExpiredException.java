package com.urlshortener.shortener.exception;

public class ShortCodeExpiredException extends RuntimeException {
    public ShortCodeExpiredException(String shortCode) {
        super("Short code has expired: " + shortCode);
    }
}
package com.urlshortener.shortener.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String baseUrl;
    private String adminApiKey;
    private int shortCodeLength = 6;

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getAdminApiKey() { return adminApiKey; }
    public void setAdminApiKey(String adminApiKey) { this.adminApiKey = adminApiKey; }

    public int getShortCodeLength() { return shortCodeLength; }
    public void setShortCodeLength(int shortCodeLength) { this.shortCodeLength = shortCodeLength; }
}
CREATE TABLE short_urls (
    id               BIGSERIAL    PRIMARY KEY,
    short_code       VARCHAR(20)  NOT NULL UNIQUE,
    original_url     TEXT         NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    expires_at       TIMESTAMPTZ,
    click_count      BIGINT       NOT NULL DEFAULT 0,
    last_accessed_at TIMESTAMPTZ
);

CREATE INDEX idx_short_urls_short_code ON short_urls (short_code);
CREATE INDEX idx_short_urls_expires_at ON short_urls (expires_at)
    WHERE expires_at IS NOT NULL;
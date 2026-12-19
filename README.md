# URL Shortener

> A URL shortener project built with Java 21, Spring Boot 3, PostgreSQL, and Docker.

[![CI](https://github.com/ArseniHv/url-shortener/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ArseniHv/url-shortener/actions)

## What it does

Takes a long URL and returns a short alias. Tracks click analytics per link.
Supports custom aliases, expiry dates, and admin-key-protected management endpoints.

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5 |
| Persistence | Spring Data JPA + PostgreSQL 16 |
| DB Migrations | Flyway |
| Security | Spring Security (API key filter) |
| Build | Maven 3.9 |
| Containers | Docker + Docker Compose |
| Tests | JUnit 5 + Mockito + Testcontainers |
| CI | GitHub Actions |

## Requirements

**To run only:**
- Docker Desktop

**To run and develop:**
- Docker Desktop
- JDK 21
- Maven 3.9+
- IntelliJ IDEA (recommended) or VS Code

## Quick Start
```bash
cp .env.example .env        # set your own ADMIN_API_KEY
docker compose up --build
```

App is available at `http://localhost:8080`

## API Reference

> **Windows users:** replace single quotes `'` with double quotes `"` and escape inner quotes with `\"` in curl commands.

### POST /api/urls — Create a short URL (public)
```bash
curl -X POST http://localhost:8080/api/urls \
  -H "Content-Type: application/json" \
  -d '{"originalUrl": "https://example.com/some/long/path"}'
```
Response `201`:
```json
{
  "shortCode": "1",
  "shortUrl": "http://localhost:8080/1",
  "originalUrl": "https://example.com/some/long/path",
  "createdAt": "2024-01-15T10:30:00Z",
  "expiresAt": null
}
```

### POST /api/urls — With custom alias and expiry
```bash
curl -X POST http://localhost:8080/api/urls \
  -H "Content-Type: application/json" \
  -d '{"originalUrl": "https://example.com", "customAlias": "my-link", "expiresAt": "2025-12-31T23:59:59Z"}'
```

### GET /{shortCode} — Redirect (public)
```bash
curl -L http://localhost:8080/my-link
```
Response: `302 Found` → redirects to original URL

### GET /api/urls/{shortCode}/stats — Analytics (admin)
```bash
curl http://localhost:8080/api/urls/my-link/stats \
  -H "X-API-Key: your-admin-key"
```
Response `200`:
```json
{
  "shortCode": "my-link",
  "originalUrl": "https://example.com",
  "clickCount": 42,
  "createdAt": "2024-01-15T10:30:00Z",
  "lastAccessedAt": "2024-01-20T08:15:00Z",
  "expiresAt": "2025-12-31T23:59:59Z"
}
```

### DELETE /api/urls/{shortCode} — Delete (admin)
```bash
curl -X DELETE http://localhost:8080/api/urls/my-link \
  -H "X-API-Key: your-admin-key"
```
Response: `204 No Content`

### GET /actuator/health — Health check (public)
```bash
curl http://localhost:8080/actuator/health
```
## Link Management

| Scenario | How |
|---|---|
| Link that lasts forever | Don't set `expiresAt` (default) |
| Link that auto-expires | Set `expiresAt` when creating |
| Disable a link immediately | Use the DELETE endpoint |

## Running Tests
```bash
mvn test        # unit tests only (no Docker needed)
mvn verify      # unit tests + integration tests (Docker required)
```

## Architecture
```
Request
  └── RateLimitFilter          (sliding window per IP)
        └── ApiKeyAuthFilter   (protects admin endpoints)
              └── UrlController
                    └── UrlService
                          └── ShortUrlRepository
                                └── PostgreSQL
```

## Environment Variables

| Variable | Description | Default |
|---|---|---|
| `DB_URL` | JDBC connection string | `jdbc:postgresql://localhost:5432/shortener` |
| `DB_USER` | Database username | `shortener` |
| `DB_PASS` | Database password | `shortener` |
| `BASE_URL` | Public base URL for short links | `http://localhost:8080` |
| `ADMIN_API_KEY` | API key for admin endpoints | `changeme-in-production` |
| `app.rate-limit.requests-per-minute` | Max URL creations per IP per minute | `30` |
| `app.rate-limit.trust-forwarded-for` | Take the client IP from `X-Forwarded-For` (only behind a proxy that sets it; otherwise clients could spoof it) | `false` |

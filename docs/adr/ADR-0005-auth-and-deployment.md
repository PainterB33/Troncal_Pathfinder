# ADR-0005: Cookie authentication and deployment packaging

**Status:** Accepted for authentication and local packaging; public hosting deferred

## Context

Favorites belong to registered users, while route planning remains public. The
local application needs a repeatable way to start PostgreSQL and the API. A
public, free deployment depends on provider limits and is evaluated separately.

## Decision

Hash passwords with BCrypt and issue a seven-day HS256 JWT after registration
or login. Store it in an HttpOnly, SameSite=Lax cookie; set Secure when the
`prod` profile is active. Read the cookie only for identity and favorite routes.
Require authentication for favorites and verify ownership on mutations. Supply
`JWT_SECRET` through the environment; production startup fails if it is absent
or shorter than 32 bytes. For local use without the production profile, a
temporary random secret may be generated. Package the local database and API
with Docker Compose. The public hosting provider is not selected here; the
deployment attempt belongs to T5.4.

## Alternatives discarded

- Store a JWT in browser-accessible storage: rejected because scripts could
  read it; the session is instead held in an HttpOnly cookie.
- Persist server-side HTTP sessions: rejected in favor of stateless API
  authentication.
- Put production secrets in the repository or use a fixed fallback: rejected
  because deployments must provide their own secret.

## Consequences

Favorite endpoints are protected while route searches remain available to
visitors. Local sessions end when the process restarts if no local secret is
configured. There is no login-attempt limit, email verification, or password
recovery. The current Compose file starts `db` and `api`; frontend serving and
public deployment remain pending. CSRF is disabled in the API security
configuration; this choice and its same-origin assumptions should be reviewed
if the deployment model changes.

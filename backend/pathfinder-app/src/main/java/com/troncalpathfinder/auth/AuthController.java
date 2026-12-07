package com.troncalpathfinder.auth;

import com.troncalpathfinder.api.InvalidRequestException;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public final class AuthController {
    private static final Duration TOKEN_LIFETIME = Duration.ofDays(7);

    private final AccountService accountService;
    private final Environment environment;
    private final String configuredCookieSecure;
    private final String configuredCookieSameSite;

    public AuthController(
            AccountService accountService,
            Environment environment,
            @Value("${app.cookie.secure:}") String configuredCookieSecure,
            @Value("${app.cookie.same-site:}") String configuredCookieSameSite) {
        this.accountService = accountService;
        this.environment = environment;
        this.configuredCookieSecure = configuredCookieSecure;
        this.configuredCookieSameSite = configuredCookieSameSite;
    }

    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AccountService.AccountResponse> register(@RequestBody RegisterRequest request) {
        if (request == null) throw new InvalidRequestException("Request body is required");
        AccountService.AuthenticatedAccount authenticated = accountService.register(
                request.email(), request.password(), request.lang());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, sessionCookie(authenticated.token(), TOKEN_LIFETIME).toString())
                .cacheControl(CacheControl.noStore())
                .body(authenticated.account());
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AccountService.AccountResponse> login(@RequestBody LoginRequest request) {
        if (request == null) throw new InvalidRequestException("Request body is required");
        AccountService.AuthenticatedAccount authenticated = accountService.login(request.email(), request.password());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(authenticated.token(), TOKEN_LIFETIME).toString())
                .cacheControl(CacheControl.noStore())
                .body(authenticated.account());
    }

    @PostMapping(value = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LogoutResponse> logout() {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie("", Duration.ZERO).toString())
                .cacheControl(CacheControl.noStore())
                .body(new LogoutResponse("OK"));
    }

    @GetMapping("/me")
    public ResponseEntity<AccountService.AccountResponse> me(@AuthenticationPrincipal Jwt jwt) {
        AccountService.AccountResponse response = jwt == null
                ? AccountService.AccountResponse.anonymous()
                : accountService.me(jwt.getSubject());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    private ResponseCookie sessionCookie(String token, Duration maxAge) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        String configuredSameSite = normalizeSameSite(configuredCookieSameSite);
        boolean secure = resolveCookieSecure(production, configuredSameSite);
        String sameSite = configuredSameSite != null ? configuredSameSite : secure ? "None" : "Lax";
        if ("None".equals(sameSite) && !secure) {
            throw new IllegalStateException("SameSite=None requires a secure session cookie");
        }
        return ResponseCookie.from(CookieBearerTokenResolver.COOKIE_NAME, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    private boolean resolveCookieSecure(boolean production, String configuredSameSite) {
        if (configuredCookieSecure == null || configuredCookieSecure.isBlank()) {
            return production || "None".equals(configuredSameSite);
        }
        return switch (configuredCookieSecure.trim().toLowerCase(Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalStateException("COOKIE_SECURE must be true or false");
        };
    }

    private static String normalizeSameSite(String value) {
        if (value == null || value.isBlank()) return null;
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "lax" -> "Lax";
            case "strict" -> "Strict";
            case "none" -> "None";
            default -> throw new IllegalStateException("COOKIE_SAME_SITE must be Lax, Strict, or None");
        };
    }

    public record RegisterRequest(String email, String password, String lang) { }
    public record LoginRequest(String email, String password) { }
    public record LogoutResponse(String status) { }
}

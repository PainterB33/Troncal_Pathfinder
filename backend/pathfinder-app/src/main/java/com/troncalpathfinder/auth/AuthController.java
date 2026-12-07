package com.troncalpathfinder.auth;

import com.troncalpathfinder.api.InvalidRequestException;
import java.time.Duration;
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

    public AuthController(AccountService accountService, Environment environment) {
        this.accountService = accountService;
        this.environment = environment;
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
        return ResponseCookie.from(CookieBearerTokenResolver.COOKIE_NAME, token)
                .httpOnly(true)
                .secure(production)
                .sameSite(production ? "None" : "Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    public record RegisterRequest(String email, String password, String lang) { }
    public record LoginRequest(String email, String password) { }
    public record LogoutResponse(String status) { }
}

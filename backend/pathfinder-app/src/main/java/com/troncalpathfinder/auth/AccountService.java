package com.troncalpathfinder.auth;

import com.troncalpathfinder.api.InvalidRequestException;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class AccountService {
    private static final Duration TOKEN_LIFETIME = Duration.ofDays(7);
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    public AccountService(JdbcClient jdbc, PasswordEncoder passwordEncoder,
                          JwtEncoder jwtEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    public AuthenticatedAccount register(String email, String password, String lang) {
        String normalizedEmail = validateEmail(email);
        if (password == null || password.length() < 8) {
            throw new InvalidRequestException("password must contain at least 8 characters");
        }
        String language = validateLanguage(lang);
        long id;
        try {
            id = jdbc.sql("""
                            INSERT INTO app_user (email, password_hash, lang)
                            VALUES (:email, :passwordHash, :lang) RETURNING id
                            """)
                    .param("email", normalizedEmail)
                    .param("passwordHash", passwordEncoder.encode(password))
                    .param("lang", language)
                    .query(Long.class)
                    .single();
        } catch (DuplicateKeyException exception) {
            throw new AccountAlreadyExistsException();
        }
        return authenticatedAccount(id, normalizedEmail, language);
    }

    public AuthenticatedAccount login(String email, String password) {
        String normalizedEmail = validateEmail(email);
        if (password == null || password.isEmpty()) {
            throw new InvalidRequestException("password is required");
        }
        AccountRow account = jdbc.sql("""
                        SELECT id, email, password_hash, lang FROM app_user WHERE lower(email) = :email
                        """)
                .param("email", normalizedEmail)
                .query((rs, row) -> new AccountRow(rs.getLong("id"), rs.getString("email"),
                        rs.getString("password_hash"), rs.getString("lang")))
                .optional().orElse(null);
        if (account == null || !passwordEncoder.matches(password, account.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return authenticatedAccount(account.id(), account.email(), account.lang());
    }

    public AccountResponse me(String subject) {
        long id;
        try {
            id = Long.parseLong(subject);
        } catch (NumberFormatException exception) {
            return AccountResponse.anonymous();
        }
        return jdbc.sql("SELECT id, email, lang FROM app_user WHERE id = :id")
                .param("id", id)
                .query((rs, row) -> new AccountResponse(true, rs.getLong("id"),
                        rs.getString("email"), rs.getString("lang")))
                .optional().orElseGet(AccountResponse::anonymous);
    }

    private AuthenticatedAccount authenticatedAccount(long id, String email, String lang) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(Long.toString(id))
                .issuedAt(now)
                .expiresAt(now.plus(TOKEN_LIFETIME))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new AuthenticatedAccount(new AccountResponse(true, id, email, lang), token);
    }

    private static String validateEmail(String email) {
        if (email == null) throw new InvalidRequestException("email is required");
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new InvalidRequestException("email must be a valid email address");
        }
        return normalized;
    }

    private static String validateLanguage(String lang) {
        String language = lang == null || lang.isBlank() ? "es" : lang.trim();
        if (!language.equals("es") && !language.equals("en")) {
            throw new InvalidRequestException("lang must be es or en");
        }
        return language;
    }

    private record AccountRow(long id, String email, String passwordHash, String lang) { }
    public record AccountResponse(boolean authenticated, Long id, String email, String lang) {
        static AccountResponse anonymous() {
            return new AccountResponse(false, null, null, null);
        }
    }
    public record AuthenticatedAccount(AccountResponse account, String token) { }
}

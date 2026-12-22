package com.paytrace.auth;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AuthController {
    record Login(String username, String password) {}
    record Token(String token, String username, String role) {}

    private record Failures(int count, Instant since) {}
    private final java.util.Map<String, Failures> failures = new java.util.concurrent.ConcurrentHashMap<>();
    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;

    public AuthController(AppUserRepository users, PasswordEncoder passwords, JwtEncoder jwt) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
    }

    @PostMapping("/api/auth/login")
    Token login(@RequestBody Login in) {
        String name = String.valueOf(in.username());
        Instant cutoff = Instant.now().minusSeconds(300);
        failures.values().removeIf(f -> f.since().isBefore(cutoff));
        var past = failures.get(name);
        if (past != null && past.count() >= 5) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Try again in 5 minutes");
        }
        AppUser u = users.findByUsername(name)
                .filter(x -> in.password() != null && passwords.matches(in.password(), x.passwordHash))
                .orElseThrow(() -> {
                    failures.merge(name, new Failures(1, Instant.now()),
                            (old, one) -> new Failures(old.count() + 1, old.since()));
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong login");
                });
        var claims = JwtClaimsSet.builder().subject(u.username).claim("role", u.role)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Token(jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                u.username, u.role);
    }
}

package com.paytrace.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    private final SecretKey key;

    /** A random key per start: no secret in the code, and users sign in again after a restart. */
    public SecurityConfig() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return http.csrf(c -> c.disable())
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/transactions/**",
                                "/reconciliation/**", "/exceptions", "/settlements", "/reports",
                                "/audit", "/users").permitAll()
                        .requestMatchers("/api/users/**").hasRole("ADMIN")
                        .requestMatchers("/error", "/api/auth/login", "/swagger-ui.html",
                                "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/transactions")
                        .hasAnyRole("ADMIN", "OPERATIONS_MANAGER", "ANALYST")
                        .requestMatchers(HttpMethod.POST, "/api/reconciliation/run")
                        .hasAnyRole("ADMIN", "OPERATIONS_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/exceptions/**")
                        .hasAnyRole("ADMIN", "OPERATIONS_MANAGER", "ANALYST")
                        .requestMatchers(HttpMethod.PATCH, "/api/exceptions/**")
                        .hasAnyRole("ADMIN", "OPERATIONS_MANAGER", "ANALYST")
                        .requestMatchers("/api/audit-logs", "/api/events/**")
                        .hasAnyRole("ADMIN", "OPERATIONS_MANAGER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean JwtEncoder jwtEncoder() { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    @Bean JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    CommandLineRunner demoUsers(AppUserRepository users, PasswordEncoder encoder,
                                @Value("${demo.password:paytrace-demo}") String password,
                                @Value("${VIEWER_PASSWORD:}") String viewerPassword) {
        return args -> {
            if (users.count() > 0) return;
            String[][] demo = {{"admin", "ADMIN"}, {"manager", "OPERATIONS_MANAGER"},
                    {"analyst", "ANALYST"}, {"viewer", "VIEWER"}};
            for (String[] d : demo) {
                AppUser u = new AppUser();
                u.username = d[0];
                u.role = d[1];
                u.passwordHash = encoder.encode(
                        d[1].equals("VIEWER") && !viewerPassword.isBlank() ? viewerPassword : password);
                users.save(u);
            }
        };
    }
}

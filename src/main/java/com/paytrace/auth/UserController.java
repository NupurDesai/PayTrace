package com.paytrace.auth;

import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class UserController {
    record NewUser(String username, String password, String role) {}
    record View(Long id, String username, String role) {}
    private static final Set<String> ROLES = Set.of("ADMIN", "OPERATIONS_MANAGER", "ANALYST", "VIEWER");

    private final AppUserRepository users;
    private final PasswordEncoder passwords;

    public UserController(AppUserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @GetMapping
    List<View> list() {
        return users.findAll().stream().map(u -> new View(u.id, u.username, u.role)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    View create(@RequestBody NewUser in) {
        if (in.username() == null || !in.username().matches("[a-z0-9._-]{3,40}") || in.password() == null
                || in.password().length() < 10 || in.password().length() > 72
                || in.role() == null || !ROLES.contains(in.role())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid user");
        }
        if (users.findByUsername(in.username()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username taken");
        }
        AppUser u = new AppUser();
        u.username = in.username();
        u.passwordHash = passwords.encode(in.password());
        u.role = in.role();
        users.save(u);
        return new View(u.id, u.username, u.role);
    }
}

package com.paytrace.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String username;
    @Column(name = "password_hash") public String passwordHash;
    public String role;
}

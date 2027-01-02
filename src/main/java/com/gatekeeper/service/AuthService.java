package com.gatekeeper.service;

import com.gatekeeper.config.JwtUtil;
import com.gatekeeper.exception.InvalidCredentialsException;
import com.gatekeeper.model.Admin;
import com.gatekeeper.repository.AdminRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthService {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public AuthService(AdminRepository adminRepository, PasswordEncoder passwordEncoder, JwtUtil jwtUtil) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    @PostConstruct
    public void init() {
        if (adminRepository.findByUsername("admin").isEmpty()) {
            Admin admin = new Admin();
            admin.setUsername("admin");
            admin.setPassword(passwordEncoder.encode("admin123"));
            admin.setRole("ADMIN");
            adminRepository.save(admin);
        }
    }

    /**
     * Checks the credentials and returns a JWT for the admin.
     *
     * @throws IllegalArgumentException    if the username or password is missing (400)
     * @throws InvalidCredentialsException if the username is unknown or the password is wrong (401)
     */
    public Map<String, String> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Username and password are required");
        }

        Optional<Admin> found = adminRepository.findByUsername(username.trim());
        if (found.isEmpty() || !passwordEncoder.matches(password, found.get().getPassword())) {
            throw new InvalidCredentialsException();
        }
        Admin admin = found.get();

        String token = jwtUtil.generateToken(admin.getUsername(), admin.getRole());

        Map<String, String> response = new HashMap<>();
        response.put("token", token);
        response.put("username", admin.getUsername());
        response.put("role", admin.getRole());
        return response;
    }
}

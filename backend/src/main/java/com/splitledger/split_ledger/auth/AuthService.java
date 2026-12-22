package com.splitledger.split_ledger.auth;

import com.splitledger.split_ledger.audit.AuditAction;
import com.splitledger.split_ledger.audit.AuditService;
import com.splitledger.split_ledger.common.ApiException;
import com.splitledger.split_ledger.user.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    @Transactional
    public UserResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }
        User user = new User();
        user.setName(req.name().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        User saved = userRepository.save(user);

        auditService.log(saved.getId(), null, AuditAction.USER_REGISTERED, "USER", saved.getId(),
                null, Map.of("name", saved.getName(), "email", saved.getEmail()));
        return UserResponse.from(saved);
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        User user = userRepository.findByEmail(email)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        String access = jwtService.generateAccessToken(user);
        String refresh = refreshTokenService.create(user.getId());
        auditService.log(user.getId(), null, AuditAction.USER_LOGGED_IN, "USER", user.getId(),
                null, null);
        return new LoginResponse(access, refresh, "Bearer", jwtService.accessTokenSeconds());
    }

    @Transactional
    public LoginResponse refresh(RefreshRequest request) {
        Long userId = refreshTokenService.consume(request.refreshToken());

        User user = userRepository.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        String access = jwtService.generateAccessToken(user);
        String newRefresh = refreshTokenService.create(user.getId());
        return new LoginResponse(access, newRefresh, "Bearer", jwtService.accessTokenSeconds());
    }

    @Transactional
    public void logout(RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken())
                .ifPresent(userId -> auditService.log(userId, null, AuditAction.USER_LOGGED_OUT,
                        "USER", userId, null, null));
    }
}
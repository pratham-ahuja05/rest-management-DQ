package com.deepquantica.restaurant.auth;

import com.deepquantica.restaurant.auth.dto.LoginRequest;
import com.deepquantica.restaurant.auth.dto.LoginResponse;
import com.deepquantica.restaurant.common.ApiException;
import com.deepquantica.restaurant.security.JwtService;
import com.deepquantica.restaurant.user.AppUser;
import com.deepquantica.restaurant.user.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AppUserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        AppUser user = userRepository.findByUsername(request.username())
                .filter(AppUser::isActive)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                // Same error for unknown user and wrong password: no username enumeration.
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Invalid username or password"));

        return new LoginResponse(
                jwtService.generateToken(user),
                "Bearer",
                jwtService.getExpiration().toSeconds(),
                user.getUsername(),
                user.getRole(),
                user.getBranchId());
    }
}

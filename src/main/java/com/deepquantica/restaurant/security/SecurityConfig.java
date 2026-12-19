package com.deepquantica.restaurant.security;

import com.deepquantica.restaurant.user.AppUserRepository;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Layer 1 of authorization: coarse role rules per URL.
 * Layer 2 (role checks and branch scoping) lives in the services.
 */
@Configuration
public class SecurityConfig {

    private static final String MANAGER = "MANAGER";
    private static final String WAITER = "WAITER";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtService jwtService,
                                                   AppUserRepository userRepository,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable) // stateless bearer-token API, no cookies
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // Inventory and ingredient management: managers only
                        .requestMatchers("/api/v1/inventory/**", "/api/v1/ingredients/**").hasRole(MANAGER)
                        // Menu: everyone in the branch reads, managers write
                        .requestMatchers(HttpMethod.GET, "/api/v1/menu-items/**").hasAnyRole(MANAGER, WAITER)
                        .requestMatchers("/api/v1/menu-items/**").hasRole(MANAGER)
                        // Orders: cancel and complete are manager-only
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/cancel", "/api/v1/orders/*/complete")
                        .hasRole(MANAGER)
                        .requestMatchers("/api/v1/orders/**").hasAnyRole(MANAGER, WAITER)
                        .requestMatchers("/api/v1/assistant/**").hasAnyRole(MANAGER, WAITER)
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userRepository),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

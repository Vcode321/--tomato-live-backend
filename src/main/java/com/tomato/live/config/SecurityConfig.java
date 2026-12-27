package com.tomato.live.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.tomato.live.security.JwtAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtFilter) {
        this.jwtFilter = jwtFilter;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {

        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(
                                "/docs",
                                "/docs/**",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/actuator/health"
                        ).permitAll()

                        .requestMatchers("/api/eval/**").permitAll()
                        .requestMatchers("/api/payments/webhook").permitAll()

                        .requestMatchers(HttpMethod.POST, "/api/orders")
                                .hasRole("CUSTOMER")

                        .requestMatchers(HttpMethod.POST, "/api/orders/*/status")
                                .hasAnyRole("RESTAURANT", "RIDER", "ADMIN")

                        .requestMatchers(HttpMethod.POST, "/api/riders/*/location")
                                .hasRole("RIDER")

                        .requestMatchers(HttpMethod.GET, "/api/riders/*/offers")
                                .hasRole("RIDER")

                        .requestMatchers(HttpMethod.POST, "/api/riders/*/offers/*/accept")
                                .hasRole("RIDER")

                        .requestMatchers("/api/support/**")
                                .hasAnyRole("CUSTOMER", "ADMIN")

                        .requestMatchers("/api/orders/**")
                                .authenticated()

                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtFilter,
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
package edu.cit.dingding.tabletap.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.http.MediaType;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import edu.cit.dingding.tabletap.auth.service.TokenBlocklist;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// This configuration secures the API with stateless JWT authentication.
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtEncoder jwtEncoder(@Value("${app.jwt.secret}") String secret) {
        return NimbusJwtEncoder.withSecretKey(secretKey(secret)).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(@Value("${app.jwt.secret}") String secret, TokenBlocklist tokenBlocklist) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(secret))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> revocationValidator = jwt -> jwt.getId() != null && tokenBlocklist.isRevoked(jwt.getId())
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token has been revoked", null))
                : OAuth2TokenValidatorResult.success();
        decoder.setJwtValidator(revocationValidator);
        return decoder;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origin:http://localhost:5173}") String origin) {
        CorsConfiguration configuration = new CorsConfiguration();
        var allowedOrigins = new java.util.ArrayList<>(
                java.util.Arrays.stream(origin.split(","))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .toList());
        if (allowedOrigins.contains("http://localhost:5173")
                && !allowedOrigins.contains("http://localhost:5174")) {
            allowedOrigins.add("http://localhost:5174");
        }
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, exception) -> {
            response.setStatus(401);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Unauthorized\",\"errors\":{},\"fieldErrors\":{}}");
        };
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, exception) -> {
            response.setStatus(403);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Forbidden\",\"errors\":{},\"fieldErrors\":{}}");
        };
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt ->
                java.util.List.of(new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))));
        return converter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler
    ) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(authenticationEntryPoint).accessDeniedHandler(accessDeniedHandler))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/restaurants/mine").hasRole("OWNER")
                        .requestMatchers(HttpMethod.PUT, "/api/restaurants/mine").hasRole("OWNER")
                        .requestMatchers(HttpMethod.GET, "/api/restaurants", "/api/restaurants/*", "/api/restaurants/*/menu", "/api/restaurants/*/floor-plan").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/restaurants/mine/menu").hasRole("OWNER")
                        .requestMatchers(HttpMethod.PUT, "/api/restaurants/mine/menu/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.DELETE, "/api/restaurants/mine/menu/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/resend-verification").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/payments/return").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/reset-password/validate").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/diner").hasRole("DINER")
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/staff").hasRole("STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/owner").hasRole("OWNER")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/restaurant-applications/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/restaurant-applications").hasRole("DINER")
                        .requestMatchers(HttpMethod.GET, "/api/availability").hasRole("DINER")
                        .requestMatchers(HttpMethod.POST, "/api/reservations").hasRole("DINER")
                        .requestMatchers(HttpMethod.POST, "/api/reservations/*/payment/retry").hasRole("DINER")
                        .requestMatchers(HttpMethod.GET, "/api/reservations/me").hasRole("DINER")
                        .requestMatchers(HttpMethod.PUT, "/api/reservations/**").hasRole("DINER")
                        .requestMatchers(HttpMethod.POST, "/api/reservations/*/cancel").hasRole("DINER")
                        .requestMatchers(HttpMethod.GET, "/api/reservations").hasAnyRole("STAFF", "OWNER")
                        .requestMatchers(HttpMethod.PATCH, "/api/reservations/*/status").hasAnyRole("STAFF", "OWNER")
                        .requestMatchers(HttpMethod.GET, "/api/reports/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.POST, "/api/tables/**", "/api/floor-plans/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.PUT, "/api/tables/**", "/api/floor-plans/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.DELETE, "/api/tables/**", "/api/floor-plans/**").hasRole("OWNER")
                        .requestMatchers(HttpMethod.GET, "/api/tables/**", "/api/floor-plans/**").authenticated()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer.authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)));
        return http.build();
    }

    private SecretKey secretKey(String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.length() < 32 || keyBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 characters");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }
}

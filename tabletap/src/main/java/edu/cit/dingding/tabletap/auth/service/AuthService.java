package edu.cit.dingding.tabletap.auth.service;

import edu.cit.dingding.tabletap.auth.dto.AuthResponse;
import edu.cit.dingding.tabletap.auth.dto.LoginRequest;
import edu.cit.dingding.tabletap.auth.dto.RegisterRequest;
import edu.cit.dingding.tabletap.user.dto.UserResponse;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.model.Role;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

// This service registers users and authenticates login requests.
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserService userService;
    private final TokenService tokenService;
    private final String ownerSignupCode;

    public AuthService(UserService userService, TokenService tokenService,
            @Value("${app.auth.owner-signup-code:}") String ownerSignupCode) {
        this.userService = userService;
        this.tokenService = tokenService;
        this.ownerSignupCode = ownerSignupCode;
    }

    public AuthResponse register(RegisterRequest request) {
        User user;
        if ("OWNER".equals(request.accountType())) {
            if (!validOwnerSignupCode(request.ownerSignupCode())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid owner signup code is required");
            }
            user = userService.createWithRole(request.fullName(), request.email(), request.phone(), request.password(), Role.OWNER);
        } else {
            user = userService.registerDiner(request.fullName(), request.email(), request.phone(), request.password());
        }
        return createAuthResponse(user);
    }

    private boolean validOwnerSignupCode(String candidate) {
        if (ownerSignupCode.isBlank() || candidate == null) return false;
        return java.security.MessageDigest.isEqual(
                ownerSignupCode.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                candidate.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public AuthResponse login(LoginRequest request) {
        User user = userService.findByEmail(request.email())
                .filter(account -> userService.passwordMatches(account, request.password()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS));
        return createAuthResponse(user);
    }

    private AuthResponse createAuthResponse(User user) {
        return new AuthResponse(tokenService.createToken(user), UserResponse.from(user));
    }
}

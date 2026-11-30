package edu.cit.dingding.tabletap.auth.service;

import edu.cit.dingding.tabletap.auth.dto.AuthResponse;
import edu.cit.dingding.tabletap.auth.dto.LoginRequest;
import edu.cit.dingding.tabletap.auth.dto.RegisterRequest;
import edu.cit.dingding.tabletap.user.dto.UserResponse;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import edu.cit.dingding.tabletap.restaurant.service.RestaurantApplicationService;
import edu.cit.dingding.tabletap.auth.dto.GenericMessageResponse;
import org.springframework.transaction.annotation.Transactional;

// This service registers users and authenticates login requests.
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserService userService;
    private final TokenService tokenService;
    private final EmailVerificationService emailVerification;
    private final RestaurantApplicationService restaurantApplications;

    public AuthService(UserService userService, TokenService tokenService, EmailVerificationService emailVerification, RestaurantApplicationService restaurantApplications) {
        this.userService = userService;
        this.tokenService = tokenService;
        this.emailVerification = emailVerification;
        this.restaurantApplications = restaurantApplications;
    }

    @Transactional
    public GenericMessageResponse register(RegisterRequest request) {
        User user = userService.registerUnverifiedDiner(request.fullName(), request.email(), request.phone(), request.password());
        if ("OWNER".equals(request.accountType())) {
            if (request.restaurantName() == null || request.restaurantName().isBlank() || request.restaurantAddress() == null || request.restaurantAddress().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant name and address are required for an owner application");
            restaurantApplications.apply(user, request.restaurantName(), request.restaurantAddress(), request.restaurantDescription());
        }
        boolean emailSent = emailVerification.send(user);
        return new GenericMessageResponse(emailSent
                ? "Account created. A verification link was sent to your email; verify it before signing in."
                : "Account created, but no verification email was delivered because SMTP is not configured. Configure SMTP, then request a resend from the sign-in page.");
    }

    public AuthResponse login(LoginRequest request) {
        User user = userService.findByEmail(request.email())
                .filter(account -> userService.passwordMatches(account, request.password()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS));
        if (Boolean.FALSE.equals(user.getEmailVerified())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Please verify your email before signing in. You can request a new verification link below.");
        return createAuthResponse(user);
    }

    private AuthResponse createAuthResponse(User user) {
        return new AuthResponse(tokenService.createToken(user), UserResponse.from(user));
    }
}

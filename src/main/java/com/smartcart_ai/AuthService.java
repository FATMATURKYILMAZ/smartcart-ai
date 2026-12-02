
package com.smartcart_ai;

import com.smartcart_ai.dto.AuthResponse;
import com.smartcart_ai.dto.LoginRequest;
import com.smartcart_ai.dto.RegisterRequest;
import com.smartcart_ai.dto.UpdateProfileRequest;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.smartcart_ai.dto.ChangePasswordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.time.LocalDateTime;

@Service
public class AuthService {

        private final UserRepository userRepository;
        private final PasswordResetTokenRepository passwordResetTokenRepository;
        private final PasswordEncoder passwordEncoder;
        private final AuthenticationManager authenticationManager;
        private final JwtService jwtService;

        public AuthService(
                        UserRepository userRepository,
                        PasswordEncoder passwordEncoder,
                        AuthenticationManager authenticationManager,
                        JwtService jwtService,
                        PasswordResetTokenRepository passwordResetTokenRepository) {

                this.userRepository = userRepository;
                this.passwordEncoder = passwordEncoder;
                this.authenticationManager = authenticationManager;
                this.jwtService = jwtService;
                this.passwordResetTokenRepository = passwordResetTokenRepository;
        }

        public AuthResponse register(RegisterRequest request) {

                String email = request.getEmail().trim().toLowerCase();

                if (userRepository.existsByEmail(email)) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "An account with this email already exists.");
                }

                User user = new User();
                user.setFullName(request.getFullName().trim());
                user.setEmail(email);
                user.setPassword(passwordEncoder.encode(request.getPassword()));

                // Public registration only creates customer accounts.
                // Seller accounts will require a separate controlled process.
                user.setRole(UserRole.CUSTOMER);

                User savedUser = userRepository.save(user);

                String token = jwtService.generateToken(savedUser);

                return new AuthResponse(
                                token,
                                "Bearer",
                                savedUser.getId(),
                                savedUser.getFullName(),
                                savedUser.getEmail(),
                                savedUser.getRole());
        }

        public AuthResponse login(LoginRequest request) {

                String email = request.getEmail().trim().toLowerCase();

                authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(
                                                email,
                                                request.getPassword()));

                User user = userRepository.findByEmail(email)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "User not found."));

                String token = jwtService.generateToken(user);

                return new AuthResponse(
                                token,
                                "Bearer",
                                user.getId(),
                                user.getFullName(),
                                user.getEmail(),
                                user.getRole());
        }

        public void changePassword(
                        User user,
                        ChangePasswordRequest request) {
                if (!passwordEncoder.matches(
                                request.getCurrentPassword(),
                                user.getPassword())) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Current password is incorrect.");
                }

                if (passwordEncoder.matches(
                                request.getNewPassword(),
                                user.getPassword())) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "New password must be different from the current password.");
                }

                user.setPassword(
                                passwordEncoder.encode(request.getNewPassword()));

                userRepository.save(user);
        }

        public AuthResponse updateProfile(
                        User user,
                        UpdateProfileRequest request) {

                String fullName = request.getFullName().trim();

                user.setFullName(fullName);

                User updatedUser = userRepository.save(user);

                return new AuthResponse(
                                null,
                                "Bearer",
                                updatedUser.getId(),
                                updatedUser.getFullName(),
                                updatedUser.getEmail(),
                                updatedUser.getRole());
        }

private String generateResetToken() {
    SecureRandom secureRandom = new SecureRandom();

    byte[] randomBytes = new byte[32];
    secureRandom.nextBytes(randomBytes);

    return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(randomBytes);
}

private String hashToken(String token) {
    try {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");

        byte[] hash = digest.digest(
                token.getBytes(StandardCharsets.UTF_8)
        );

        return HexFormat.of().formatHex(hash);

    } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException(
                "SHA-256 algorithm is not available.", e
        );
    }
}

public String createPasswordResetToken(String email) {

    String normalizedEmail = email.trim().toLowerCase();

    User user = userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No account found with this email."
            ));

    // Remove the previous reset token, if one exists.
    passwordResetTokenRepository.deleteByUser(user);

    // Generate a new secure token.
    String rawToken = generateResetToken();

    // Store only the SHA-256 hash.
    String tokenHash = hashToken(rawToken);

    PasswordResetToken resetToken = new PasswordResetToken(
            tokenHash,
            user,
            LocalDateTime.now().plusMinutes(15)
    );

    passwordResetTokenRepository.save(resetToken);

    // Return the original token for the email link.
    return rawToken;
}

public void resetPassword(String rawToken, String newPassword) {

    String tokenHash = hashToken(rawToken);

    PasswordResetToken resetToken =
            passwordResetTokenRepository.findByTokenHash(tokenHash)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Invalid or expired password reset link."
                    ));

    if (resetToken.isExpired()) {
        passwordResetTokenRepository.delete(resetToken);

        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid or expired password reset link."
        );
    }

    User user = resetToken.getUser();

    user.setPassword(passwordEncoder.encode(newPassword));

    userRepository.save(user);

    // A reset token can only be used once.
    passwordResetTokenRepository.delete(resetToken);
}

}

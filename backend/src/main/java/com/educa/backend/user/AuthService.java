package com.educa.backend.user;

import java.util.Optional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.security.JwtService;
import com.educa.backend.user.dto.ChangePasswordRequest;
import com.educa.backend.user.dto.LoginRequest;
import com.educa.backend.user.dto.RegisterRequest;
import com.educa.backend.user.dto.TokenResponse;
import com.educa.backend.user.dto.UserDto;

import org.springframework.http.HttpStatus;

@Service
public class AuthService {

    private final List<ManagedAccountLock> managedAccountLocks;
    private final List<AccountClosureGuard> closureGuards;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserMapper userMapper;
    private final long refreshTtlSeconds;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthenticationManager authenticationManager,
                       UserMapper userMapper, EducaProperties properties, List<ManagedAccountLock> managedAccountLocks,
            List<AccountClosureGuard> closureGuards) {
        this.managedAccountLocks = managedAccountLocks;
        this.closureGuards = closureGuards;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.userMapper = userMapper;
        this.refreshTtlSeconds = properties.jwt().refreshTtlSeconds();
    }

    @Transactional
    public UserDto register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("Un compte existe déjà pour cet email");
        }
        Role learner = roleRepository.findByName(RoleName.LEARNER)
                .orElseThrow(() -> new IllegalStateException("Rôle LEARNER absent — vérifier les migrations"));

        User user = new User();
        user.setEmail(request.email().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPreferredLanguage(request.preferredLanguage() != null ? request.preferredLanguage() : "fr");
        user.setCountry(request.country());
        user.addRole(learner);
        return userMapper.toDto(userRepository.save(user));
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        explainClosedManagedAccount(request);
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password()));

        User user = userRepository.findByLogin(request.email())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Identifiants invalides"));

        return issueTokens(user);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken) {
        String hash = sha256(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Jeton de rafraîchissement invalide"));

        if (!stored.isActive()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Jeton de rafraîchissement expiré ou révoqué");
        }
        if (!stored.getUser().isEnabled()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Compte désactivé");
        }
        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        return issueTokens(stored.getUser());
    }

    /**
     * Change le mot de passe après vérification de l'actuel, puis révoque toutes les sessions (refresh tokens)
     * de l'utilisateur : les autres appareils devront se reconnecter. Renvoie de nouveaux jetons pour la session
     * courante. Mot de passe actuel faux → {@code 400} (et non {@code 401}, qui déclencherait côté client
     * une tentative de rafraîchissement de session).
     */
    @Transactional
    public TokenResponse changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Utilisateur introuvable"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mot de passe actuel incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le nouveau mot de passe doit être différent de l'actuel");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
        // Révocation entité par entité (et non par UPDATE groupé) : le contexte de persistance reste cohérent
        refreshTokenRepository.findByUser_IdAndRevokedFalse(userId).forEach(token -> token.setRevoked(true));
        return issueTokens(user);
    }

    /** Révoque toutes les sessions de l'utilisateur sauf celle du jeton transmis. */
    @Transactional
    public void revokeOtherSessions(Long userId, String currentRefreshToken) {
        String current = sha256(currentRefreshToken);
        refreshTokenRepository.findByUser_IdAndRevokedFalse(userId).stream()
                .filter(token -> !token.getTokenHash().equals(current))
                .forEach(token -> token.setRevoked(true));
    }

    /**
     * Clôture demandée par la personne elle-même : même effet que la mise à la corbeille par un admin (connexion
     * refusée, sessions révoquées, restaurable). Un administrateur doit passer par un autre administrateur, pour ne
     * jamais laisser la plateforme sans admin.
     */
    @Transactional
    public void closeAccount(Long userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Utilisateur introuvable"));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mot de passe incorrect");
        }
        if (user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN)) {
            throw new ConflictException("Un compte administrateur ne peut être supprimé que par un autre administrateur");
        }
        if (user.getUsername() != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Ton compte est géré par ton école : demande-lui de l'archiver");
        }
        for (AccountClosureGuard guard : closureGuards) {
            String reason = guard.blockingReason(userId);
            if (reason != null) {
                throw new ConflictException(reason);
            }
        }
        user.setDeletedAt(Instant.now());
        user.setEnabled(false);
        refreshTokenRepository.findByUser_IdAndRevokedFalse(userId).forEach(token -> token.setRevoked(true));
    }

    /**
     * Compte d'élève fermé par son école, avec le bon mot de passe : on explique pourquoi (au lieu de « identifiants
     * invalides »), sans rien révéler à qui ne connaît pas le mot de passe.
     */
    private void explainClosedManagedAccount(LoginRequest request) {
        userRepository.findByLogin(request.email())
                .filter(user -> user.getUsername() != null && !user.isEnabled() && user.getDeletedAt() == null)
                .filter(user -> passwordEncoder.matches(request.password(), user.getPasswordHash()))
                .flatMap(user -> managedAccountLocks.stream().map(l -> l.lockOf(user.getId()))
                        .flatMap(Optional::stream).findFirst())
                .ifPresent(lock -> {
                    throw new ApiException(HttpStatus.FORBIDDEN, lock.suspended()
                            ? "Ton compte a été suspendu par ton école (" + lock.schoolName() + "). Contacte ton école."
                            : "Ton compte a été fermé par ton école (" + lock.schoolName() + "). Contacte ton école.",
                            lock.suspended() ? "SCHOOL_ACCOUNT_SUSPENDED" : "SCHOOL_ACCOUNT_ARCHIVED",
                            java.util.Map.of("school", lock.schoolName()));
                });
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken)).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    private TokenResponse issueTokens(User user) {
        List<String> roles = user.getRoles().stream().map(r -> r.getName().name()).toList();
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), roles,
                user.isMustChangePassword());

        String rawRefresh = generateRawToken();
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(sha256(rawRefresh));
        refreshToken.setExpiresAt(Instant.now().plusSeconds(refreshTtlSeconds));
        refreshTokenRepository.save(refreshToken);

        return new TokenResponse(accessToken, rawRefresh, jwtService.getAccessTtlSeconds(), userMapper.toDto(user));
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

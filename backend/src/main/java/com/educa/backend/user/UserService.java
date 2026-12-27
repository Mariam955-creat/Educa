package com.educa.backend.user;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.educa.backend.translation.TranslationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.user.dto.AdminUserDto;
import com.educa.backend.user.dto.MemberProfileDto;
import com.educa.backend.user.dto.PublicProfileDto;
import com.educa.backend.user.dto.TrashedUserDto;
import com.educa.backend.user.dto.UpdateMeRequest;
import com.educa.backend.user.dto.UserDto;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserMapper userMapper;
    private final RefreshTokenRepository refreshTokenRepository;
    private final List<UserDeletionGuard> deletionGuards;
    private final InstructorRequestService instructorRequestService;
    private final PasswordEncoder passwordEncoder;
    private final com.educa.backend.security.AccessRevocations accessRevocations;

    private final TranslationService translations;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, UserMapper userMapper,
                       RefreshTokenRepository refreshTokenRepository, List<UserDeletionGuard> deletionGuards,
                       InstructorRequestService instructorRequestService, PasswordEncoder passwordEncoder,
                       com.educa.backend.security.AccessRevocations accessRevocations,
                       TranslationService translations) {
        this.translations = translations;
        this.accessRevocations = accessRevocations;
        this.passwordEncoder = passwordEncoder;
        this.instructorRequestService = instructorRequestService;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userMapper = userMapper;
        this.refreshTokenRepository = refreshTokenRepository;
        this.deletionGuards = deletionGuards;
    }

    /** Identifiants des administrateurs actifs (destinataires des notifications de modération). */
    @Transactional(readOnly = true)
    public List<Long> activeAdminIds() {
        return userRepository.findByRoles_NameAndEnabledTrueAndDeletedAtIsNull(RoleName.ADMIN).stream()
                .map(User::getId)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserDto getById(Long id) {
        return userMapper.toDto(loadById(id));
    }

    // ---------- comptes gérés par une école (module school) ----------

    /** Domaine réservé (RFC 2606) des emails techniques des comptes élèves : jamais utilisé pour un envoi. */
    public static final String MANAGED_EMAIL_DOMAIN = "eleves.omnia.invalid";

    /**
     * Crée le compte d'un élève : connexion par identifiant, mot de passe provisoire à changer, sans email réel
     * (ni notification par email), profil privé.
     */
    @Transactional
    public Long createManagedAccount(String fullName, String username, String rawPassword, String preferredLanguage) {
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("L'identifiant " + username + " est déjà utilisé");
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(username.toLowerCase(java.util.Locale.ROOT) + "@" + MANAGED_EMAIL_DOMAIN);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setMustChangePassword(true);
        user.setFullName(fullName.trim());
        user.setPreferredLanguage(preferredLanguage != null ? preferredLanguage : "fr");
        user.setEmailNotifications(false);
        user.setProfilePublic(false);
        user.addRole(roleRepository.findByName(RoleName.LEARNER)
                .orElseThrow(() -> new IllegalStateException("Rôle LEARNER absent — vérifier les migrations")));
        return userRepository.save(user).getId();
    }

    /** Nouveau mot de passe provisoire ; les sessions ouvertes du compte sont fermées. */
    @Transactional
    public void resetManagedPassword(Long userId, String rawPassword) {
        User user = loadById(userId);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setMustChangePassword(true);
        refreshTokenRepository.findByUser_IdAndRevokedFalse(userId).forEach(token -> token.setRevoked(true));
    }

    /** Active ou désactive un compte géré par une école (désactivé : sessions fermées). */
    @Transactional
    public void setManagedEnabled(Long userId, boolean enabled) {
        User user = loadById(userId);
        user.setEnabled(enabled);
        if (!enabled) {
            closeSessions(userId);
        } else {
            accessRevocations.clear(userId);
        }
    }

    /** Ferme toutes les sessions du compte, y compris les jetons d'accès encore valides. */
    private void closeSessions(Long userId) {
        refreshTokenRepository.findByUser_IdAndRevokedFalse(userId).forEach(token -> token.setRevoked(true));
        accessRevocations.revoke(userId);
    }

    @Transactional
    public void renameManaged(Long userId, String fullName) {
        loadById(userId).setFullName(fullName.trim());
    }

    /** Comptes d'élèves par id, en une requête (listes de l'espace école). */
    @Transactional(readOnly = true)
    public java.util.Map<Long, com.educa.backend.user.dto.ManagedAccountDto> managedAccounts(java.util.Collection<Long> ids) {
        return userRepository.findAllById(ids).stream().collect(java.util.stream.Collectors.toMap(User::getId,
                user -> new com.educa.backend.user.dto.ManagedAccountDto(user.getId(), user.getFullName(),
                        user.getUsername(), user.isMustChangePassword(), user.isEnabled())));
    }

    /**
     * Compte élève créé par une école : accès limité aux cours de la licence (pas d'achat, pas de profil public, pas
     * d'avis, pas de candidature formateur ; le compte est géré par l'école).
     */
    @Transactional(readOnly = true)
    public boolean isManagedAccount(Long userId) {
        return userRepository.findById(userId).map(user -> user.getUsername() != null).orElse(false);
    }

    /** Refuse l'action à un compte élève ({@code 403}), avec le message donné. */
    public void forbidManagedAccount(Long userId, String message) {
        if (isManagedAccount(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, message);
        }
    }

    /** Compte n'ayant pas encore remplacé son mot de passe provisoire. */
    @Transactional(readOnly = true)
    public boolean mustChangePassword(Long userId) {
        return loadById(userId).isMustChangePassword();
    }

    /** Id du compte actif portant cet email (pour d'autres modules, ex. désigner un gestionnaire d'école). */
    @Transactional(readOnly = true)
    public java.util.Optional<Long> findActiveIdByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email.trim())
                .filter(user -> user.isEnabled() && user.getDeletedAt() == null)
                .map(User::getId);
    }

    /** Ajoute un rôle à un compte (sans effet s'il l'a déjà) ; il apparaît dans le jeton au prochain rafraîchissement. */
    @Transactional
    public void grantRole(Long userId, RoleName roleName) {
        User user = loadById(userId);
        if (user.getRoles().stream().noneMatch(role -> role.getName() == roleName)) {
            user.addRole(roleRepository.findByName(roleName)
                    .orElseThrow(() -> new IllegalStateException("Rôle " + roleName + " absent — vérifier les migrations")));
            userRepository.save(user);
        }
    }

    /** Retire un rôle (sans effet s'il ne l'a pas) ; effet au prochain rafraîchissement du jeton. */
    @Transactional
    public void revokeRole(Long userId, RoleName roleName) {
        User user = loadById(userId);
        if (user.getRoles().removeIf(role -> role.getName() == roleName)) {
            userRepository.save(user);
        }
    }

    /** Confirmation d'une action sensible par le mot de passe du compte ({@code 400} s'il est faux). */
    @Transactional(readOnly = true)
    public void requirePassword(Long userId, String password) {
        if (password == null || !passwordEncoder.matches(password, loadById(userId).getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mot de passe incorrect");
        }
    }

    /** Nom d'affichage d'un utilisateur (pour les DTO d'autres modules). */
    @Transactional(readOnly = true)
    public String displayNameById(Long id) {
        return userRepository.findById(id).map(User::getFullName).orElse("—");
    }

    @Transactional
    public UserDto update(Long id, UpdateMeRequest request) {
        User user = loadById(id);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.preferredLanguage() != null) {
            user.setPreferredLanguage(request.preferredLanguage());
        }
        // Champs facultatifs : absent = inchangé, chaîne vide = effacé
        if (request.headline() != null) user.setHeadline(blankToNull(request.headline()));
        if (request.bio() != null) user.setBio(blankToNull(request.bio()));
        if (request.country() != null) user.setCountry(blankToNull(request.country()));
        if (request.phone() != null) user.setPhone(blankToNull(request.phone()));
        if (request.emailNotifications() != null) user.setEmailNotifications(request.emailNotifications());
        if (request.profilePublic() != null) {
            if (request.profilePublic() && user.getUsername() != null) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Le profil d'un compte élève reste privé");
            }
            user.setProfilePublic(request.profilePublic());
        }
        return userMapper.toDto(userRepository.save(user));
    }

    /**
     * Page de profil d'un membre, vue par {@code viewerId}. Un profil masqué ou un compte fermé répond {@code 404},
     * comme un membre inexistant, sauf pour la personne elle-même.
     */
    @Transactional(readOnly = true)
    public MemberProfileDto memberProfile(Long id, Long viewerId) {
        return memberProfile(id, viewerId, null);
    }

    /** Idem, titre et biographie traduits dans {@code lang} quand une traduction automatique existe. */
    @Transactional(readOnly = true)
    public MemberProfileDto memberProfile(Long id, Long viewerId, String lang) {
        User user = userRepository.findById(id)
                .filter(u -> u.isEnabled() && u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Profil introuvable"));
        boolean instructor = user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.INSTRUCTOR);
        boolean visible = instructor || user.isProfilePublic();
        if (!visible && !id.equals(viewerId)) {
            throw new ResourceNotFoundException("Profil introuvable");
        }
        var found = localizeProfile(user, lang);
        return new MemberProfileDto(user.getId(), user.getFullName(),
                TranslationService.pick(found, PROFILE, user.getId(), "headline", user.getHeadline()),
                TranslationService.pick(found, PROFILE, user.getId(), "bio", user.getBio()),
                UserPhotoService.photoUrl(user), instructor, user.getCreatedAt(), visible);
    }

    /** Auteurs publics des comptes actifs (ni désactivés ni supprimés) ; les autres sont absents du résultat. */
    @Transactional(readOnly = true)
    public java.util.Map<Long, com.educa.backend.user.dto.PublicAuthorDto> activeAuthors(java.util.Collection<Long> ids) {
        if (ids.isEmpty()) {
            return java.util.Map.of();
        }
        return userRepository.findAllById(ids).stream()
                .filter(u -> u.isEnabled() && u.getDeletedAt() == null)
                .collect(java.util.stream.Collectors.toMap(User::getId,
                        u -> new com.educa.backend.user.dto.PublicAuthorDto(u.getFullName(), u.getHeadline(),
                                u.getCountry(), UserPhotoService.photoUrl(u))));
    }

    /** Profil public (formateur d'un cours) : nom, titre et biographie — jamais d'email ni de téléphone. */
    @Transactional(readOnly = true)
    public PublicProfileDto publicProfile(Long id) {
        return publicProfile(id, null);
    }

    /** Idem, titre et biographie traduits dans {@code lang} quand une traduction automatique existe. */
    @Transactional(readOnly = true)
    public PublicProfileDto publicProfile(Long id, String lang) {
        return userRepository.findById(id)
                .map(u -> {
                    var found = localizeProfile(u, lang);
                    return new PublicProfileDto(u.getFullName(),
                            TranslationService.pick(found, PROFILE, u.getId(), "headline", u.getHeadline()),
                            TranslationService.pick(found, PROFILE, u.getId(), "bio", u.getBio()),
                            UserPhotoService.photoUrl(u));
                })
                .orElse(new PublicProfileDto("—", null, null, null));
    }

    /** Titres de profil traduits (auteurs de témoignages…) : id → titre, l'original sans traduction. */
    @Transactional(readOnly = true)
    public Map<Long, String> localizedHeadlines(Map<Long, String> headlines, String lang) {
        if (lang == null || lang.isBlank() || headlines.isEmpty()) {
            return headlines;
        }
        var found = translations.localize(lang, TranslationService.items(PROFILE, "headline", headlines));
        Map<Long, String> out = new java.util.HashMap<>();
        headlines.forEach((id, h) -> out.put(id, TranslationService.pick(found, PROFILE, id, "headline", h)));
        return out;
    }

    static final String PROFILE = "PROFILE";

    private Map<String, Map<Long, Map<String, String>>> localizeProfile(User u, String lang) {
        if (lang == null || lang.isBlank()) {
            return Map.of();
        }
        Map<String, String> fields = new java.util.LinkedHashMap<>();
        if (StringUtils.hasText(u.getHeadline())) fields.put("headline", u.getHeadline());
        if (StringUtils.hasText(u.getBio())) fields.put("bio", u.getBio());
        return fields.isEmpty() ? Map.of()
                : translations.localize(lang, List.of(new TranslationService.Item(PROFILE, u.getId(), null, fields)));
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private User loadById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
    }

    // ---------- administration ----------

    /** Compteurs d'utilisateurs pour le tableau de bord admin. */
    @Transactional(readOnly = true)
    public UserStats stats(java.time.Instant newSince) {
        return new UserStats(userRepository.countByDeletedAtIsNull(),
                userRepository.countByRoles_NameAndDeletedAtIsNull(RoleName.LEARNER),
                userRepository.countByRoles_NameAndDeletedAtIsNull(RoleName.INSTRUCTOR),
                userRepository.countByRoles_NameAndDeletedAtIsNull(RoleName.ADMIN),
                userRepository.countByEnabledFalseAndDeletedAtIsNull(),
                userRepository.countByCreatedAtAfterAndDeletedAtIsNull(newSince),
                instructorRequestService.countPending());
    }

    public record UserStats(long total, long learners, long instructors, long admins, long disabled, long recent,
            long instructorRequests) {
    }

    @Transactional(readOnly = true)
    public Page<AdminUserDto> adminList(String q, Pageable pageable) {
        String normalizedQ = StringUtils.hasText(q) ? q.trim() : null;
        return userRepository.search(normalizedQ, pageable).map(userMapper::toAdminDto);
    }

    @Transactional
    public AdminUserDto updateRoles(Long id, Set<String> roleNames) {
        User user = loadById(id);
        Set<Role> resolved = new HashSet<>();
        for (String name : roleNames) {
            RoleName roleName = parseRoleName(name);
            resolved.add(roleRepository.findByName(roleName)
                    .orElseThrow(() -> new IllegalStateException("Rôle " + roleName + " absent — vérifier les migrations")));
        }
        if (id.equals(CurrentUser.id()) && resolved.stream().noneMatch(r -> r.getName() == RoleName.ADMIN)) {
            throw new ConflictException("Vous ne pouvez pas retirer votre propre rôle administrateur");
        }
        user.setRoles(resolved);
        if (resolved.stream().anyMatch(r -> r.getName() != RoleName.LEARNER)) {
            instructorRequestService.closePendingAsApproved(id); // rôle accordé à la main : la demande est soldée
        }
        return userMapper.toAdminDto(userRepository.save(user));
    }

    @Transactional
    public AdminUserDto updateStatus(Long id, boolean enabled) {
        if (!enabled && id.equals(CurrentUser.id())) {
            throw new ConflictException("Vous ne pouvez pas désactiver votre propre compte");
        }
        User user = loadById(id);
        user.setEnabled(enabled);
        if (!enabled) {
            closeSessions(id);
        }
        return userMapper.toAdminDto(userRepository.save(user));
    }

    // ---------- corbeille ----------

    /**
     * Met un compte à la corbeille : il est désactivé (connexion et rafraîchissement de session refusés), ses
     * sessions sont révoquées et il disparaît des listes. Restaurable.
     */
    @Transactional
    public void softDelete(Long id) {
        if (id.equals(CurrentUser.id())) {
            throw new ConflictException("Vous ne pouvez pas supprimer votre propre compte");
        }
        User user = loadById(id);
        if (user.getDeletedAt() == null) {
            user.setDeletedAt(java.time.Instant.now());
            user.setEnabled(false);
            closeSessions(id);
        }
    }

    @Transactional
    public AdminUserDto restore(Long id) {
        User user = loadById(id);
        user.setDeletedAt(null);
        user.setEnabled(true);
        return userMapper.toAdminDto(user);
    }

    /**
     * Suppression définitive, depuis la corbeille uniquement. Efface en cascade inscriptions, achats,
     * certificats et avis du compte ; refusée (409) si une garde s'y oppose (formateur ayant des cours).
     */
    @Transactional
    public void deletePermanently(Long id) {
        User user = loadById(id);
        if (user.getDeletedAt() == null) {
            throw new ConflictException("Mettez d'abord le compte à la corbeille");
        }
        for (UserDeletionGuard guard : deletionGuards) {
            String reason = guard.blockingReason(id);
            if (reason != null) {
                throw new ConflictException(reason);
            }
        }
        refreshTokenRepository.deleteByUser_Id(id);
        userRepository.delete(user);
    }

    @Transactional(readOnly = true)
    public List<TrashedUserDto> trash() {
        return userRepository.findByDeletedAtIsNotNullOrderByDeletedAtDesc().stream()
                .map(u -> new TrashedUserDto(u.getId(), u.getEmail(), u.getFullName(),
                        u.getRoles().stream().map(r -> r.getName().name()).collect(java.util.stream.Collectors.toSet()),
                        u.getDeletedAt()))
                .toList();
    }

    private static RoleName parseRoleName(String name) {
        try {
            return RoleName.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rôle inconnu : " + name);
        }
    }
}

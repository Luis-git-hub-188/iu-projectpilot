package de.iu.projectpilot.service;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Role;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.domain.Tenant;
import de.iu.projectpilot.repository.AppUserRepository;
import de.iu.projectpilot.repository.ProjectRepository;
import de.iu.projectpilot.repository.RoleRepository;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UserService {

    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final AppUserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUserService;
    private final AccessControlService accessControlService;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;

    public UserService(
        AppUserRepository userRepository,
        RoleRepository roleRepository,
        PasswordEncoder passwordEncoder,
        CurrentUserService currentUserService,
        AccessControlService accessControlService,
        ProjectRepository projectRepository,
        TaskRepository taskRepository
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUserService = currentUserService;
        this.accessControlService = accessControlService;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
    }

    @Transactional(readOnly = true)
    public List<AppUser> findAllUsersInTenant() {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        if (!accessControlService.canManageUsers(currentUser)) {
            throw new SecurityException("Keine Berechtigung zur Benutzerverwaltung.");
        }

        return userRepository.findByTenant(currentUser.getTenant());
    }

    @Transactional(readOnly = true)
    public List<AppUser> findAllUsersInTenantForAssignment() {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        return userRepository.findByTenant(currentUser.getTenant());
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> findById(Long id) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        return userRepository.findById(id)
            .filter(user -> isSameTenant(currentUser, user));
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }

        return userRepository.findByEmail(normalizeEmail(email));
    }

    @Transactional
    public AppUser createUser(
        String email,
        String firstName,
        String lastName,
        String rawPassword,
        Set<RoleType> roleTypes,
        boolean enabled
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        if (!accessControlService.canManageUsers(currentUser)) {
            throw new SecurityException("Keine Berechtigung zum Anlegen von Benutzern.");
        }

        validateCreateUserInput(email, firstName, lastName, rawPassword, roleTypes);

        String normalizedEmail = normalizeEmail(email);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("E-Mail-Adresse bereits vergeben: " + normalizedEmail);
        }

        AppUser newUser = new AppUser();
        newUser.setTenant(currentUser.getTenant());
        newUser.setEmail(normalizedEmail);
        newUser.setFirstName(firstName.trim());
        newUser.setLastName(lastName.trim());
        newUser.setPasswordHash(passwordEncoder.encode(rawPassword));
        newUser.setEnabled(enabled);
        newUser.setRoles(resolveRoles(roleTypes));

        return userRepository.save(newUser);
    }

    @Transactional
    public AppUser updateUser(
        Long userId,
        String firstName,
        String lastName,
        String rawPassword,
        Set<RoleType> roleTypes,
        boolean enabled
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        if (!accessControlService.canManageUsers(currentUser)) {
            throw new SecurityException("Keine Berechtigung zur Benutzerbearbeitung.");
        }

        AppUser user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("Benutzer nicht gefunden: " + userId));

        if (!isSameTenant(currentUser, user)) {
            throw new SecurityException("Mandantenfremder Zugriff nicht erlaubt.");
        }

        validateUpdateUserInput(firstName, lastName, roleTypes);

        if (isSameUser(currentUser, user) && !enabled) {
            throw new IllegalArgumentException("Der aktuell angemeldete Benutzer darf nicht deaktiviert werden.");
        }

        user.setFirstName(firstName.trim());
        user.setLastName(lastName.trim());
        user.setEnabled(enabled);
        user.setRoles(resolveRoles(roleTypes));

        if (rawPassword != null && !rawPassword.isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
        }

        return userRepository.save(user);
    }

    @Transactional
    public void setUserEnabled(Long userId, boolean enabled) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        if (!accessControlService.canManageUsers(currentUser)) {
            throw new SecurityException("Keine Berechtigung.");
        }

        AppUser user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("Benutzer nicht gefunden."));

        if (!isSameTenant(currentUser, user)) {
            throw new SecurityException("Mandantenfremder Zugriff nicht erlaubt.");
        }

        if (isSameUser(currentUser, user) && !enabled) {
            throw new IllegalArgumentException("Der aktuell angemeldete Benutzer darf nicht deaktiviert werden.");
        }

        user.setEnabled(enabled);
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public Tenant getCurrentTenant() {
        return currentUserService.getCurrentUserOrThrow().getTenant();
    }

    /**
     * Löscht einen Benutzer endgültig. Nur Admins des gleichen Mandanten dürfen das,
     * niemand darf sich selbst löschen, und ein Benutzer, der noch als Projektleiter,
     * Projektmitglied oder in Aufgaben referenziert ist, kann nicht gelöscht werden
     * (referenzielle Integrität) – in diesem Fall bitte deaktivieren statt löschen.
     */
    @Transactional
    public void deleteUser(Long userId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        AppUser user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("Benutzer nicht gefunden."));

        if (!accessControlService.canDeleteUser(currentUser, user)) {
            throw new SecurityException("Keine Berechtigung zum Löschen dieses Benutzers.");
        }

        if (isSameUser(currentUser, user)) {
            throw new IllegalArgumentException("Der aktuell angemeldete Benutzer kann sich nicht selbst löschen.");
        }

        if (projectRepository.existsByProjectManager(user)) {
            throw new IllegalStateException(
                "Benutzer kann nicht gelöscht werden: er ist noch als Projektleiter zugewiesen. " +
                "Bitte zuerst einen anderen Projektleiter zuweisen oder den Benutzer deaktivieren.");
        }

        if (projectRepository.existsByMembersContaining(user)) {
            throw new IllegalStateException(
                "Benutzer kann nicht gelöscht werden: er ist noch Mitglied in mindestens einem Projekt. " +
                "Bitte zuerst aus den Projekten entfernen oder den Benutzer deaktivieren.");
        }

        if (taskRepository.existsByAssignee(user) || taskRepository.existsByCreatedBy(user)) {
            throw new IllegalStateException(
                "Benutzer kann nicht gelöscht werden: es existieren noch zugeordnete Aufgaben. " +
                "Bitte zuerst Aufgaben neu zuordnen oder den Benutzer deaktivieren.");
        }

        userRepository.delete(user);
    }

    private void validateCreateUserInput(
        String email,
        String firstName,
        String lastName,
        String rawPassword,
        Set<RoleType> roleTypes
    ) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Die E-Mail-Adresse darf nicht leer sein.");
        }

        if (!EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new IllegalArgumentException("Die E-Mail-Adresse ist ungültig.");
        }

        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Das Passwort darf nicht leer sein.");
        }

        validateUpdateUserInput(firstName, lastName, roleTypes);
    }

    private void validateUpdateUserInput(
        String firstName,
        String lastName,
        Set<RoleType> roleTypes
    ) {
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("Der Vorname darf nicht leer sein.");
        }

        if (lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Der Nachname darf nicht leer sein.");
        }

        if (roleTypes == null || roleTypes.isEmpty()) {
            throw new IllegalArgumentException("Es muss mindestens eine Rolle ausgewählt werden.");
        }
    }

    private Set<Role> resolveRoles(Set<RoleType> roleTypes) {
        Set<Role> roles = new HashSet<>();

        for (RoleType roleType : roleTypes) {
            Role role = roleRepository.findByType(roleType)
                .orElseThrow(() -> new IllegalStateException("Rolle nicht gefunden: " + roleType));

            roles.add(role);
        }

        return roles;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isSameTenant(AppUser currentUser, AppUser otherUser) {
        if (currentUser == null || otherUser == null) {
            return false;
        }

        if (currentUser.getTenant() == null || otherUser.getTenant() == null) {
            return false;
        }

        return currentUser.getTenant().getId().equals(otherUser.getTenant().getId());
    }

    private boolean isSameUser(AppUser currentUser, AppUser otherUser) {
        if (currentUser == null || otherUser == null) {
            return false;
        }

        if (currentUser.getId() == null || otherUser.getId() == null) {
            return false;
        }

        return currentUser.getId().equals(otherUser.getId());
    }
}
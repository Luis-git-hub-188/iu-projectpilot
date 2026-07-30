package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.AppUserRepository;
import de.iu.projectpilot.repository.ProjectRepository;
import de.iu.projectpilot.repository.RoleRepository;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.AccessControlService;
import de.iu.projectpilot.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private AppUserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private CurrentUserService currentUserService;
    @Mock private AccessControlService accessControlService;
    @Mock private ProjectRepository projectRepository;
    @Mock private TaskRepository taskRepository;

    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserService userService;

    private Tenant tenant;
    private AppUser adminUser;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, roleRepository, passwordEncoder,
            currentUserService, accessControlService, projectRepository, taskRepository);

        tenant = new Tenant("Test GmbH");
        tenant.setId(1L);

        Role adminRole = new Role(RoleType.ADMIN);
        adminRole.setId(1L);

        adminUser = new AppUser();
        adminUser.setId(1L);
        adminUser.setTenant(tenant);
        adminUser.setEmail("admin@test.com");
        adminUser.setFirstName("Admin");
        adminUser.setLastName("User");
        adminUser.setPasswordHash(passwordEncoder.encode("secret"));
        adminUser.setEnabled(true);
        adminUser.setRoles(Set.of(adminRole));
    }

    @Test
    void passwort_wird_mit_bcrypt_gehasht() {
        String rawPassword = "geheimesPasswort123";
        String hash = passwordEncoder.encode(rawPassword);

        assertThat(hash).isNotEqualTo(rawPassword);
        assertThat(passwordEncoder.matches(rawPassword, hash)).isTrue();
    }

    @Test
    void benutzer_anlegen_speichert_gehashtes_passwort() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canManageUsers(adminUser)).thenReturn(true);
        when(userRepository.existsByEmail("new@test.com")).thenReturn(false);

        Role empRole = new Role(RoleType.EMPLOYEE);
        empRole.setId(3L);
        when(roleRepository.findByType(RoleType.EMPLOYEE)).thenReturn(Optional.of(empRole));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });

        AppUser created = userService.createUser("new@test.com", "Max", "Muster",
            "plaintext123", Set.of(RoleType.EMPLOYEE), true);

        assertThat(created.getPasswordHash()).isNotEqualTo("plaintext123");
        assertThat(passwordEncoder.matches("plaintext123", created.getPasswordHash())).isTrue();
    }

    @Test
    void benutzer_ohne_admin_rolle_kann_nicht_benutzer_anlegen() {
        Role empRole = new Role(RoleType.EMPLOYEE);
        empRole.setId(3L);
        AppUser empUser = new AppUser();
        empUser.setId(2L);
        empUser.setTenant(tenant);
        empUser.setEmail("emp@test.com");
        empUser.setFirstName("Emp");
        empUser.setLastName("User");
        empUser.setEnabled(true);
        empUser.setRoles(Set.of(empRole));
        empUser.setPasswordHash("hash");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(empUser);
        when(accessControlService.canManageUsers(empUser)).thenReturn(false);

        assertThatThrownBy(() -> userService.createUser("x@test.com", "X", "Y",
            "pw", Set.of(RoleType.EMPLOYEE), true))
            .isInstanceOf(SecurityException.class);
    }

    @Test
    void deaktivierter_benutzer_hat_enabled_false() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canManageUsers(adminUser)).thenReturn(true);
        when(userRepository.existsByEmail("disabled@test.com")).thenReturn(false);

        Role empRole = new Role(RoleType.EMPLOYEE);
        empRole.setId(3L);
        when(roleRepository.findByType(RoleType.EMPLOYEE)).thenReturn(Optional.of(empRole));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        AppUser created = userService.createUser("disabled@test.com", "Deakt", "Iviert",
            "pw123", Set.of(RoleType.EMPLOYEE), false);

        assertThat(created.isEnabled()).isFalse();
    }

    @Test
    void ungueltige_email_ohne_at_wird_abgelehnt() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canManageUsers(adminUser)).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser("keine-email-adresse", "Max", "Muster",
            "pw123", Set.of(RoleType.EMPLOYEE), true))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ungültig");
    }

    @Test
    void ungueltige_email_ohne_domain_endung_wird_abgelehnt() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canManageUsers(adminUser)).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser("max@lokalhost", "Max", "Muster",
            "pw123", Set.of(RoleType.EMPLOYEE), true))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void email_wird_beim_speichern_getrimmt_und_kleingeschrieben() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canManageUsers(adminUser)).thenReturn(true);
        when(userRepository.existsByEmail("neu@test.com")).thenReturn(false);

        Role empRole = new Role(RoleType.EMPLOYEE);
        empRole.setId(3L);
        when(roleRepository.findByType(RoleType.EMPLOYEE)).thenReturn(Optional.of(empRole));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        AppUser created = userService.createUser("  NEU@TEST.com  ", "Max", "Muster",
            "pw123", Set.of(RoleType.EMPLOYEE), true);

        assertThat(created.getEmail()).isEqualTo("neu@test.com");
    }

    @Test
    void benutzer_kann_sich_nicht_selbst_loeschen() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(accessControlService.canDeleteUser(adminUser, adminUser)).thenReturn(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        assertThatThrownBy(() -> userService.deleteUser(1L))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("selbst");
    }

    @Test
    void benutzer_ohne_admin_rolle_kann_niemanden_loeschen() {
        AppUser target = new AppUser();
        target.setId(2L);
        target.setTenant(tenant);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));
        when(accessControlService.canDeleteUser(adminUser, target)).thenReturn(false);

        assertThatThrownBy(() -> userService.deleteUser(2L))
            .isInstanceOf(SecurityException.class);
    }

    @Test
    void benutzer_der_noch_projektleiter_ist_kann_nicht_geloescht_werden() {
        AppUser target = new AppUser();
        target.setId(2L);
        target.setTenant(tenant);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));
        when(accessControlService.canDeleteUser(adminUser, target)).thenReturn(true);
        when(projectRepository.existsByProjectManager(target)).thenReturn(true);

        assertThatThrownBy(() -> userService.deleteUser(2L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Projektleiter");
    }

    @Test
    void unreferenzierter_benutzer_kann_geloescht_werden() {
        AppUser target = new AppUser();
        target.setId(2L);
        target.setTenant(tenant);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(adminUser);
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));
        when(accessControlService.canDeleteUser(adminUser, target)).thenReturn(true);
        when(projectRepository.existsByProjectManager(target)).thenReturn(false);
        when(projectRepository.existsByMembersContaining(target)).thenReturn(false);
        when(taskRepository.existsByAssignee(target)).thenReturn(false);
        when(taskRepository.existsByCreatedBy(target)).thenReturn(false);

        userService.deleteUser(2L);

        org.mockito.Mockito.verify(userRepository).delete(target);
    }
}

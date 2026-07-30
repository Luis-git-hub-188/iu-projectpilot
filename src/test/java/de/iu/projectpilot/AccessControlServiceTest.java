package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.service.AccessControlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AccessControlServiceTest {

    private AccessControlService accessControlService;

    @BeforeEach
    void setUp() {
        accessControlService = new AccessControlService();
    }

    private Tenant buildTenant(Long id) {
        Tenant t = new Tenant("Tenant " + id);
        t.setId(id);
        return t;
    }

    private Role buildRole(RoleType type) {
        Role r = new Role(type);
        r.setId((long) type.ordinal() + 1);
        return r;
    }

    private AppUser buildUser(Long id, Tenant tenant, RoleType roleType) {
        AppUser u = new AppUser();
        u.setId(id);
        u.setTenant(tenant);
        u.setEmail("user" + id + "@test.com");
        u.setFirstName("User");
        u.setLastName("" + id);
        u.setPasswordHash("hash");
        u.setEnabled(true);
        u.setRoles(Set.of(buildRole(roleType)));
        return u;
    }

    @Test
    void admin_kann_alle_projekte_im_tenant_sehen() {
        Tenant tenant = buildTenant(1L);
        AppUser admin = buildUser(1L, tenant, RoleType.ADMIN);
        AppUser other = buildUser(2L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(other);
        project.setMembers(Set.of());

        assertThat(accessControlService.canViewProject(admin, project)).isTrue();
    }

    @Test
    void employee_kann_nur_eigene_projekte_sehen() {
        Tenant tenant = buildTenant(1L);
        AppUser employee = buildUser(2L, tenant, RoleType.EMPLOYEE);
        AppUser pm = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pm);
        project.setMembers(Set.of(employee));

        assertThat(accessControlService.canViewProject(employee, project)).isTrue();
    }

    @Test
    void employee_kann_fremdes_projekt_nicht_sehen() {
        Tenant tenant = buildTenant(1L);
        AppUser employee = buildUser(2L, tenant, RoleType.EMPLOYEE);
        AppUser pm = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);
        AppUser otherEmployee = buildUser(4L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Fremdes Projekt");
        project.setProjectManager(pm);
        project.setMembers(Set.of(otherEmployee));

        assertThat(accessControlService.canViewProject(employee, project)).isFalse();
    }

    @Test
    void mandantenfremder_zugriff_ist_verboten() {
        Tenant tenant1 = buildTenant(1L);
        Tenant tenant2 = buildTenant(2L);
        AppUser admin = buildUser(1L, tenant1, RoleType.ADMIN);

        Project project = new Project();
        project.setTenant(tenant2);
        project.setName("Fremder Mandant");
        project.setMembers(Set.of());

        assertThat(accessControlService.canViewProject(admin, project)).isFalse();
    }

    @Test
    void admin_darf_jedes_projekt_loeschen_projektleiter_nur_eigene() {
        Tenant tenant = buildTenant(1L);
        AppUser admin = buildUser(1L, tenant, RoleType.ADMIN);
        AppUser pmOwner = buildUser(2L, tenant, RoleType.PROJECT_MANAGER);
        AppUser pmOther = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);
        AppUser employee = buildUser(4L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pmOwner);
        project.setMembers(Set.of(employee));

        assertThat(accessControlService.canDeleteProject(admin, project)).isTrue();
        assertThat(accessControlService.canDeleteProject(pmOwner, project)).isTrue();
        assertThat(accessControlService.canDeleteProject(pmOther, project)).isFalse();
        assertThat(accessControlService.canDeleteProject(employee, project)).isFalse();
    }

    @Test
    void aufgabe_erstellen_und_bearbeiten_admin_immer_projektleiter_nur_eigene_mitarbeiter_nur_mitglied() {
        Tenant tenant = buildTenant(1L);
        AppUser admin = buildUser(1L, tenant, RoleType.ADMIN);
        AppUser pmOwner = buildUser(2L, tenant, RoleType.PROJECT_MANAGER);
        AppUser pmOther = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);
        AppUser member = buildUser(4L, tenant, RoleType.EMPLOYEE);
        AppUser outsider = buildUser(5L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pmOwner);
        project.setMembers(Set.of(member));

        assertThat(accessControlService.canCreateTask(admin, project)).isTrue();
        assertThat(accessControlService.canCreateTask(pmOwner, project)).isTrue();
        assertThat(accessControlService.canCreateTask(pmOther, project)).isFalse();
        assertThat(accessControlService.canCreateTask(member, project)).isTrue();
        assertThat(accessControlService.canCreateTask(outsider, project)).isFalse();

        assertThat(accessControlService.canEditTask(admin, project)).isTrue();
        assertThat(accessControlService.canEditTask(pmOwner, project)).isTrue();
        assertThat(accessControlService.canEditTask(pmOther, project)).isFalse();
        assertThat(accessControlService.canEditTask(member, project)).isTrue();
        assertThat(accessControlService.canEditTask(outsider, project)).isFalse();
    }

    @Test
    void aufgabe_bearbeiten_pro_aufgabe_mitarbeiter_nur_eigene_zugewiesene_admin_und_projektleiter_alle() {
        Tenant tenant = buildTenant(1L);
        AppUser admin = buildUser(1L, tenant, RoleType.ADMIN);
        AppUser pmOwner = buildUser(2L, tenant, RoleType.PROJECT_MANAGER);
        AppUser pmOther = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);
        AppUser member = buildUser(4L, tenant, RoleType.EMPLOYEE);
        AppUser otherMember = buildUser(6L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pmOwner);
        project.setMembers(Set.of(member, otherMember));

        Task taskOfMember = new Task();
        taskOfMember.setId(100L);
        taskOfMember.setProject(project);
        taskOfMember.setTitle("Aufgabe von member");
        taskOfMember.setAssignee(member);

        // Admin und der eigene Projektleiter dürfen JEDE Aufgabe im Projekt bearbeiten -
        // ausdrücklich auch die eines Mitarbeitenden.
        assertThat(accessControlService.canEditTask(admin, project, taskOfMember)).isTrue();
        assertThat(accessControlService.canEditTask(pmOwner, project, taskOfMember)).isTrue();
        assertThat(accessControlService.canEditTask(pmOther, project, taskOfMember)).isFalse();

        // Der zugewiesene Mitarbeitende darf seine eigene Aufgabe bearbeiten ...
        assertThat(accessControlService.canEditTask(member, project, taskOfMember)).isTrue();
        // ... ein anderes Projektmitglied darf dieselbe Aufgabe NICHT bearbeiten, obwohl es im
        // selben Projekt Mitglied ist.
        assertThat(accessControlService.canEditTask(otherMember, project, taskOfMember)).isFalse();

        // Eine Aufgabe ganz ohne Verantwortlichen darf von keinem einfachen Mitarbeitenden
        // bearbeitet werden.
        Task unassignedTask = new Task();
        unassignedTask.setId(101L);
        unassignedTask.setProject(project);
        unassignedTask.setTitle("Ohne Verantwortlichen");
        assertThat(accessControlService.canEditTask(member, project, unassignedTask)).isFalse();
        assertThat(accessControlService.canEditTask(admin, project, unassignedTask)).isTrue();
        assertThat(accessControlService.canEditTask(pmOwner, project, unassignedTask)).isTrue();
    }

    @Test
    void aufgabe_loeschen_nur_admin_oder_eigener_projektleiter() {
        Tenant tenant = buildTenant(1L);
        AppUser admin = buildUser(1L, tenant, RoleType.ADMIN);
        AppUser pmOwner = buildUser(2L, tenant, RoleType.PROJECT_MANAGER);
        AppUser pmOther = buildUser(3L, tenant, RoleType.PROJECT_MANAGER);
        AppUser employee = buildUser(4L, tenant, RoleType.EMPLOYEE);

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pmOwner);
        project.setMembers(Set.of(employee));

        assertThat(accessControlService.canDeleteTask(admin, project)).isTrue();
        assertThat(accessControlService.canDeleteTask(pmOwner, project)).isTrue();
        assertThat(accessControlService.canDeleteTask(pmOther, project)).isFalse();
        assertThat(accessControlService.canDeleteTask(employee, project)).isFalse();
    }

    @Test
    void benutzer_loeschen_nur_admin_im_gleichen_mandanten() {
        Tenant tenant1 = buildTenant(1L);
        Tenant tenant2 = buildTenant(2L);
        AppUser admin = buildUser(1L, tenant1, RoleType.ADMIN);
        AppUser employeeSameTenant = buildUser(2L, tenant1, RoleType.EMPLOYEE);
        AppUser employeeOtherTenant = buildUser(3L, tenant2, RoleType.EMPLOYEE);

        assertThat(accessControlService.canDeleteUser(admin, employeeSameTenant)).isTrue();
        assertThat(accessControlService.canDeleteUser(admin, employeeOtherTenant)).isFalse();
        assertThat(accessControlService.canDeleteUser(employeeSameTenant, employeeSameTenant)).isFalse();
    }
}

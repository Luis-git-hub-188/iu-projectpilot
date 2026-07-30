package de.iu.projectpilot.repository;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    List<Project> findByTenant(Tenant tenant);

    @Query("SELECT DISTINCT p FROM Project p LEFT JOIN p.members m WHERE p.tenant = :tenant AND (p.projectManager = :user OR m = :user)")
    List<Project> findByTenantAndUserIsMemberOrManager(@Param("tenant") Tenant tenant, @Param("user") AppUser user);

    List<Project> findByTenantAndProjectManager(Tenant tenant, AppUser projectManager);

    boolean existsByProjectManager(AppUser projectManager);

    @Query("SELECT COUNT(p) > 0 FROM Project p JOIN p.members m WHERE m = :user")
    boolean existsByMembersContaining(@Param("user") AppUser user);
}

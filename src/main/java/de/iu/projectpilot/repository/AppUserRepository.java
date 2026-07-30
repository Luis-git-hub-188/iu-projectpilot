package de.iu.projectpilot.repository;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);
    List<AppUser> findByTenant(Tenant tenant);
    boolean existsByEmail(String email);
}

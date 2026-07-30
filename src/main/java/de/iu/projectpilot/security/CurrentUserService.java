package de.iu.projectpilot.security;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.repository.AppUserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class CurrentUserService {

    private final AppUserRepository userRepository;

    public CurrentUserService(AppUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Optional<String> getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            return Optional.of(auth.getName());
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> getCurrentUser() {
        return getCurrentUsername().flatMap(userRepository::findByEmail);
    }

    @Transactional(readOnly = true)
    public AppUser getCurrentUserOrThrow() {
        return getCurrentUser()
            .orElseThrow(() -> new IllegalStateException("Kein angemeldeter Benutzer"));
    }
}

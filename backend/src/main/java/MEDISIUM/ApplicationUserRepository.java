package MEDISIUM;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationUserRepository extends JpaRepository<ApplicationUser, Long> {
    Optional<ApplicationUser> findByUsernameIgnoreCase(String username);
    Optional<ApplicationUser> findByEmailIgnoreCase(String email);
    List<ApplicationUser> findAllByOrderByUsernameAsc();
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
    long countByRoleAndEnabledTrue(UserRole role);
}

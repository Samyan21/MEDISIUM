package MEDISIUM;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class UserAccountService {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,80}");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ApplicationUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserAccountService(ApplicationUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserSummary> list() {
        return users.findAllByOrderByUsernameAsc().stream().map(UserSummary::from).toList();
    }

    @Transactional
    public UserSummary create(CreateUser command) {
        String username = command.username() == null ? "" : command.username().trim();
        String email = command.email() == null ? "" : command.email().trim();
        if (!USERNAME.matcher(username).matches()) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Username must be 3-80 characters and use letters, numbers, dots, underscores or hyphens");
        }
        if (!email.isEmpty() && !EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(BAD_REQUEST, "Enter a valid email address");
        }
        if (!email.isEmpty() && users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(CONFLICT, "That verification email is already assigned to another account");
        }
        validatePassword(command.password());
        if (command.role() == null) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose an account role");
        }
        if (users.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(CONFLICT, "That username is already in use");
        }
        ApplicationUser user = users.save(new ApplicationUser(username, emptyToNull(email),
                passwordEncoder.encode(command.password()), command.role()));
        return UserSummary.from(user);
    }

    @Transactional
    public UserSummary update(long id, UpdateUser command, String currentUsername) {
        ApplicationUser user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Account not found"));
        String email = command.email() == null ? "" : command.email().trim();
        if (!email.isEmpty() && !EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(BAD_REQUEST, "Enter a valid email address");
        }
        if (!email.isEmpty() && users.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ResponseStatusException(CONFLICT, "That verification email is already assigned to another account");
        }
        if (command.role() == null) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose an account role");
        }
        if (user.getRole() == UserRole.ADMIN && command.role() != UserRole.ADMIN
                && (user.getUsername().equalsIgnoreCase(currentUsername)
                        || users.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1)) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Keep at least one active administrator and do not demote your own account");
        }
        if (command.password() != null && !command.password().isBlank()) {
            validatePassword(command.password());
            user.setPasswordHash(passwordEncoder.encode(command.password()));
        }
        user.setEmail(emptyToNull(email));
        user.setRole(command.role());
        return UserSummary.from(users.save(user));
    }

    @Transactional
    public UserSummary setEnabled(long id, boolean enabled, String currentUsername) {
        ApplicationUser user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Account not found"));
        if (!enabled && user.getUsername().equalsIgnoreCase(currentUsername)) {
            throw new ResponseStatusException(BAD_REQUEST, "You cannot disable your own account");
        }
        if (!enabled && user.getRole() == UserRole.ADMIN && user.isEnabled()
                && users.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
            throw new ResponseStatusException(BAD_REQUEST, "At least one active administrator must remain");
        }
        user.setEnabled(enabled);
        return UserSummary.from(users.save(user));
    }

    private String emptyToNull(String value) { return value == null || value.isBlank() ? null : value; }

    private void validatePassword(String password) {
        if (password == null || password.length() < 12 || password.length() > 128
                || !password.matches(".*[A-Z].*")
                || !password.matches(".*[a-z].*")
                || !password.matches(".*[0-9].*")) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Password must be 12-128 characters with upper/lowercase letters and a number");
        }
    }

    public record CreateUser(String username, String email, String password, UserRole role) { }
    public record UpdateUser(String email, String password, UserRole role) { }
    public record UserSummary(Long id, String username, String email, String role, boolean enabled) {
        static UserSummary from(ApplicationUser user) {
            return new UserSummary(user.getId(), user.getUsername(), user.getEmail(),
                    user.getRole().name().toLowerCase(Locale.ROOT), user.isEnabled());
        }
    }
}

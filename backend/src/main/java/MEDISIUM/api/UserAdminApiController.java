package MEDISIUM.api;

import java.util.List;

import MEDISIUM.UserAccountService;
import MEDISIUM.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;

@RestController
@RequestMapping("/api/admin/users")
public class UserAdminApiController {
    private final UserAccountService accounts;

    public UserAdminApiController(UserAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<UserAccountService.UserSummary> list() { return accounts.list(); }

    @PostMapping
    public UserAccountService.UserSummary create(@Valid @RequestBody NewAccount request) {
        return accounts.create(new UserAccountService.CreateUser(
                request.username(), request.email(), request.password(), request.role()));
    }

    @PutMapping("/{id}")
    public UserAccountService.UserSummary update(@PathVariable long id, @Valid @RequestBody EditAccount request,
            Authentication authentication) {
        return accounts.update(id, new UserAccountService.UpdateUser(
                request.email(), request.password(), request.role()), authentication.getName());
    }

    @PatchMapping("/{id}/enabled")
    public UserAccountService.UserSummary setEnabled(@PathVariable long id, @Valid @RequestBody EnabledUpdate update,
            Authentication authentication) {
        return accounts.setEnabled(id, update.enabled(), authentication.getName());
    }

    public record NewAccount(@NotBlank @Size(min = 3, max = 80) String username,
            @Email @Size(max = 254) String email, @NotBlank @Size(min = 12, max = 128) String password,
            @NotNull UserRole role) { }
    public record EnabledUpdate(@NotNull Boolean enabled) { }
    public record EditAccount(@Email @Size(max = 254) String email,
            @Size(max = 128) String password, @NotNull UserRole role) { }
}

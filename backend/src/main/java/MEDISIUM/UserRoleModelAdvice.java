package MEDISIUM;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(annotations = Controller.class)
public class UserRoleModelAdvice {
    @ModelAttribute("isAdmin")
    public boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    @ModelAttribute("currentUsername")
    public String currentUsername(Authentication authentication) {
        return authentication == null ? "Hospital team" : authentication.getName();
    }

    @ModelAttribute("currentRole")
    public String currentRole(Authentication authentication) {
        if (authentication == null) return "Workspace";
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority().replace("ROLE_", ""))
                .filter(role -> !role.equals("HOSPITAL"))
                .findFirst().orElse("HOSPITAL").toLowerCase(java.util.Locale.ROOT);
    }
}

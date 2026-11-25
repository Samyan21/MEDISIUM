package MEDISIUM;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class UserAdminController {
    private final UserAccountService accounts;

    public UserAdminController(UserAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/admin/users")
    public String users(Model model) {
        model.addAttribute("accounts", accounts.list());
        model.addAttribute("roles", UserRole.values());
        return "admin-users";
    }

    @PostMapping("/admin/users")
    public String create(@RequestParam String username, @RequestParam(required = false) String email,
            @RequestParam String password, @RequestParam UserRole role, RedirectAttributes redirect) {
        try {
            accounts.create(new UserAccountService.CreateUser(username, email, password, role));
            redirect.addFlashAttribute("accountMessage", "Account created. Its password is stored as a one-way hash.");
        } catch (RuntimeException error) {
            redirect.addFlashAttribute("accountError", safeMessage(error));
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/admin/users/{id}/enabled")
    public String setEnabled(@PathVariable long id, @RequestParam boolean enabled,
            Authentication authentication, RedirectAttributes redirect) {
        try {
            accounts.setEnabled(id, enabled, authentication.getName());
            redirect.addFlashAttribute("accountMessage", enabled ? "Account enabled." : "Account disabled.");
        } catch (RuntimeException error) {
            redirect.addFlashAttribute("accountError", safeMessage(error));
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/admin/users/{id}")
    public String update(@PathVariable long id, @RequestParam(required = false) String email,
            @RequestParam(required = false) String password, @RequestParam UserRole role,
            Authentication authentication, RedirectAttributes redirect) {
        try {
            accounts.update(id, new UserAccountService.UpdateUser(email, password, role), authentication.getName());
            redirect.addFlashAttribute("accountMessage", "Account details updated.");
        } catch (RuntimeException error) {
            redirect.addFlashAttribute("accountError", safeMessage(error));
        }
        return "redirect:/admin/users";
    }

    private String safeMessage(RuntimeException error) {
        if (error instanceof org.springframework.web.server.ResponseStatusException statusError) {
            return statusError.getReason();
        }
        return "The account change could not be saved.";
    }
}

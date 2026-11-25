package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.ui.Model;

@Controller
public class LoginController {

    @GetMapping("/login")
    public String login(@RequestParam(required = false) String passwordReset, @RequestParam(required = false) String mode, Model model) {
        if (passwordReset != null) {
            model.addAttribute("passwordReset", true);
        }
        if (mode != null && (mode.equals("patient") || mode.equals("hospital"))) {
            model.addAttribute("loginMode", mode);
        }
        return "login";
    }

    @GetMapping("/terms")
    public String terms() {
        return "terms";
    }

    @GetMapping("/privacy")
    public String privacy() {
        return "privacy";
    }
}

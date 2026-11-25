package MEDISIUM;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PasswordResetController {
    private final PasswordResetService resets;

    public PasswordResetController(PasswordResetService resets) {
        this.resets = resets;
    }

    @GetMapping("/forgot-password")
    public String page(HttpServletRequest request, @RequestParam(required = false) String state,
            Model model) {
        HttpSession session = request.getSession(false);
        model.addAttribute("challengeActive", resets.hasActiveChallenge(session));
        model.addAttribute("requestSent", "sent".equals(state));
        model.addAttribute("developmentConsoleMode", resets.isDevelopmentConsoleMode());
        if ("sent".equals(state)) {
            model.addAttribute("statusMessage", "If an enabled account matches that username or email, a verification code was sent.");
        } else if ("invalid".equals(state)) {
            model.addAttribute("errorMessage", "That code was not accepted. Check it and try again.");
        } else if ("expired".equals(state)) {
            model.addAttribute("errorMessage", "The code expired or reached its attempt limit. Request a new one.");
        } else if ("password".equals(state)) {
            model.addAttribute("errorMessage", "Use at least 12 characters with uppercase and lowercase letters and a number.");
        } else if ("cooldown".equals(state)) {
            model.addAttribute("statusMessage", "Wait before requesting another code.");
        } else if ("limit".equals(state)) {
            model.addAttribute("errorMessage", "The resend limit was reached. Request a new password reset.");
        }
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String request(@RequestParam("identifier") String identifier, HttpServletRequest request) {
        resets.request(request.getSession(true), identifier);
        return "redirect:/forgot-password?state=sent";
    }

    @PostMapping("/forgot-password/resend")
    public String resend(HttpServletRequest request) {
        PasswordResetService.ResendResult result = resets.resend(request.getSession(false));
        return switch (result.status()) {
            case SENT -> "redirect:/forgot-password?state=sent";
            case COOLDOWN -> "redirect:/forgot-password?state=cooldown";
            case LIMIT_REACHED -> "redirect:/forgot-password?state=limit";
            case EXPIRED -> "redirect:/forgot-password?state=expired";
        };
    }

    @PostMapping("/forgot-password/complete")
    public String complete(@RequestParam String code, @RequestParam String password,
            @RequestParam String confirmPassword, HttpServletRequest request, Model model) {
        if (!password.equals(confirmPassword)) {
            model.addAttribute("challengeActive", resets.hasActiveChallenge(request.getSession(false)));
            model.addAttribute("requestSent", true);
            model.addAttribute("developmentConsoleMode", resets.isDevelopmentConsoleMode());
            model.addAttribute("errorMessage", "The passwords do not match.");
            return "forgot-password";
        }
        PasswordResetService.Completion result = resets.complete(request.getSession(false), code, password);
        return switch (result) {
            case SUCCESS -> {
                HttpSession session = request.getSession(false);
                if (session != null) session.invalidate();
                yield "redirect:/login?passwordReset";
            }
            case INVALID -> "redirect:/forgot-password?state=invalid";
            case INVALID_PASSWORD -> "redirect:/forgot-password?state=password";
            case EXPIRED, LOCKED -> "redirect:/forgot-password?state=expired";
        };
    }
}

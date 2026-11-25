package MEDISIUM;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class OtpController {
    private final OtpChallengeService otpChallengeService;

    public OtpController(OtpChallengeService otpChallengeService) {
        this.otpChallengeService = otpChallengeService;
    }

    @GetMapping("/verify-otp")
    public String verificationPage(HttpServletRequest request,
            @RequestParam(required = false) String notice,
            @RequestParam(required = false) Long seconds,
            Model model) {
        HttpSession session = request.getSession(false);
        if (!otpChallengeService.hasActiveChallenge(session)) {
            return "redirect:/login?otpExpired";
        }
        model.addAttribute("developmentConsoleEnabled", otpChallengeService.isDevelopmentConsoleEnabled());
        if ("resent".equals(notice)) {
            model.addAttribute("statusMessage", "A new verification code was sent. It expires in five minutes.");
        } else if ("cooldown".equals(notice)) {
            model.addAttribute("statusMessage", "Please wait " + Math.max(1, seconds == null ? 1 : seconds)
                    + " seconds before requesting another code.");
        } else if ("limit".equals(notice)) {
            model.addAttribute("statusMessage", "The resend limit was reached. Sign in again to start a new verification.");
        }
        return "verify-otp";
    }

    @PostMapping("/verify-otp")
    public String verify(@RequestParam("code") String code, HttpServletRequest request, Model model) {
        HttpSession session = request.getSession(false);
        OtpChallengeService.VerificationResult result = otpChallengeService.verify(session, code);
        if (result.status() == OtpChallengeService.Status.INVALID) {
            model.addAttribute("developmentConsoleEnabled", otpChallengeService.isDevelopmentConsoleEnabled());
            model.addAttribute("errorMessage", "That code is incorrect. " + result.attemptsRemaining()
                    + " attempt(s) remain.");
            return "verify-otp";
        }
        if (result.status() != OtpChallengeService.Status.SUCCESS) {
            invalidate(session);
            SecurityContextHolder.clearContext();
            return "redirect:/login?otpExpired";
        }

        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        Authentication authentication = result.authentication();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        request.getSession(true).setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

        String destination = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_PATIENT".equals(authority.getAuthority()))
                        ? "/patient/home"
                        : authentication.getAuthorities().stream()
                                .anyMatch(authority -> "ROLE_DOCTOR".equals(authority.getAuthority()))
                                        ? "/doctor/home"
                                        : "/dashboard";
        return "redirect:" + destination;
    }

    @PostMapping("/verify-otp/resend")
    public String resend(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        try {
            OtpChallengeService.ResendResult result = otpChallengeService.resend(session);
            return switch (result.status()) {
                case SENT -> "redirect:/verify-otp?notice=resent";
                case COOLDOWN -> "redirect:/verify-otp?notice=cooldown&seconds=" + result.secondsRemaining();
                case LIMIT_REACHED -> "redirect:/verify-otp?notice=limit";
                case EXPIRED -> {
                    invalidate(session);
                    yield "redirect:/login?otpExpired";
                }
            };
        } catch (IllegalStateException deliveryUnavailable) {
            invalidate(session);
            return "redirect:/login?otpUnavailable";
        }
    }

    @PostMapping("/verify-otp/cancel")
    public String cancel(HttpServletRequest request) {
        invalidate(request.getSession(false));
        SecurityContextHolder.clearContext();
        return "redirect:/login?logout";
    }

    private void invalidate(HttpSession session) {
        if (session != null) {
            session.invalidate();
        }
    }
}

package MEDISIUM;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class RegistrationController {
    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/register")
    public String registrationPage(HttpServletRequest request,
            @RequestParam(required = false) String accountType,
            Model model) {
        // Default to patient if not specified
        String type = "hospital".equalsIgnoreCase(accountType) ? "hospital" : "patient";
        boolean isPatient = "patient".equals(type);
        boolean isHospital = "hospital".equals(type);

        model.addAttribute("accountType", type);
        model.addAttribute("isPatient", isPatient);
        model.addAttribute("isHospital", isHospital);
        model.addAttribute("developmentConsoleEnabled",
                registrationService.isDevelopmentConsoleEnabled());
        String error = switch (request.getParameter("error") == null ? "" : request.getParameter("error")) {
            case "invalidAccountType" -> "Choose a valid account type to continue.";
            case "emailRequired" -> "Use an email address when email verification is enabled.";
            case "otpUnavailable" -> "We could not send a verification code. Check the delivery configuration and try again.";
            case "activeChallenge" -> "This browser already has a verification in progress for a different account. Cancel that code before starting a new signup.";
            case "invalidRegistration" -> "Enter the required account details to request a verification code.";
            case "challengeExpired" -> "This verification session expired. Start registration again to request a new code.";
            case "emailExists" -> "An account with this email already exists. Sign in or use another email address.";
            case "mobileExists" -> "An account with this mobile number already exists. Sign in or use another number.";
            case "otpExpired" -> "Your verification code expired. Start registration again to request a new one.";
            case "otpLocked" -> "Too many incorrect codes were entered. Start registration again to request a new code.";
            case "registrationFailed" -> "We could not complete registration. Please start again.";
            case "invalidPassword" -> "Passwords must match, be 12–128 characters long, and include uppercase, lowercase, and numeric characters.";
            case "invalidHospitalDetails" -> "Enter all required hospital details and use a valid hospital email address.";
            case "registrationNumberExists" -> "That hospital license or registration number is already registered.";
            default -> null;
        };
        if (error != null) model.addAttribute("errorMessage", error);
        model.addAttribute("restartRegistration", "activeChallenge".equals(request.getParameter("error")));

        return "register";
    }

    @PostMapping("/register/request-otp")
    public String requestRegistrationOtp(@RequestParam String accountType,
            @RequestParam String identifier,
            @RequestParam String fullName,
            @RequestParam String password,
            @RequestParam String confirmPassword,
            @RequestParam(required = false) String hospitalName,
            @RequestParam(required = false) String contactPhone,
            @RequestParam(required = false) String facilityType,
            @RequestParam(required = false) String registrationNumber,
            @RequestParam(required = false) String addressLine,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String postalCode,
            @RequestParam(required = false) String website,
            HttpServletRequest request) {
        // Validate account type
        if (!"patient".equalsIgnoreCase(accountType) && !"hospital".equalsIgnoreCase(accountType)) {
            return "redirect:/register?error=invalidAccountType";
        }

        try {
            RegistrationService.RequestStatus status = registrationService.requestRegistrationOtp(
                    request.getSession(true),
                    accountType,
                    identifier,
                    fullName,
                    password,
                    confirmPassword,
                    "hospital".equalsIgnoreCase(accountType)
                            ? new HospitalRegistration.Details(hospitalName, fullName, contactPhone, facilityType,
                                    registrationNumber, addressLine, city, state, postalCode, website)
                            : null);
            return switch (status) {
                case SENT -> "redirect:/register/verify-otp?accountType=" + accountType;
                case ALREADY_ACTIVE -> "redirect:/register/verify-otp?accountType=" + accountType
                        + "&notice=already-active";
                case ACTIVE_CHALLENGE_MISMATCH -> "redirect:/register?accountType=" + accountType
                        + "&error=activeChallenge";
                case INVALID_REQUEST -> "redirect:/register?accountType=" + accountType
                        + "&error=invalidRegistration";
            };
        } catch (IllegalArgumentException invalidIdentifier) {
            registrationService.clearRegistrationSession(request.getSession(false));
            return "redirect:/register?error=emailRequired";
        } catch (IllegalStateException deliveryUnavailable) {
            registrationService.clearRegistrationSession(request.getSession(false));
            return "redirect:/register?error=otpUnavailable";
        } catch (RegistrationService.InvalidPasswordException invalidPassword) {
            return "redirect:/register?accountType=" + accountType + "&error=invalidPassword";
        } catch (RegistrationService.InvalidRegistrationDetailsException invalidDetails) {
            return "redirect:/register?accountType=" + accountType + "&error=invalidHospitalDetails";
        }

    }

    @GetMapping("/register/verify-otp")
    public String verifyOtpPage(HttpServletRequest request,
            @RequestParam String accountType,
            Model model) {
        HttpSession session = request.getSession(false);
        String activeType = registrationService.activeAccountType(session);
        if (activeType == null) {
            return "redirect:/register?error=challengeExpired";
        }
        if (!activeType.equalsIgnoreCase(accountType)) {
            return "redirect:/register?accountType=" + safeAccountType(accountType) + "&error=activeChallenge";
        }

        model.addAttribute("accountType", activeType);
        model.addAttribute("identifierHint", registrationService.activeIdentifierHint(session));
        model.addAttribute("developmentConsoleEnabled",
                registrationService.isDevelopmentConsoleEnabled());

        if ("resent".equals(request.getParameter("notice"))) {
            model.addAttribute("statusMessage", "A new verification code was sent. It expires in five minutes.");
        } else if ("cooldown".equals(request.getParameter("notice"))) {
            long seconds = 1;
            try {
                seconds = Long.parseLong(request.getParameter("seconds"));
            } catch (NumberFormatException e) {
                // Keep default
            }
            model.addAttribute("statusMessage", "Please wait " + Math.max(1, seconds)
                    + " seconds before requesting another code.");
        } else if ("limit".equals(request.getParameter("notice"))) {
            model.addAttribute("statusMessage", "The resend limit was reached. Please start a new registration.");
        } else if ("already-active".equals(request.getParameter("notice"))) {
            model.addAttribute("statusMessage", "A code for this account is already active. Use it below or request a new one after the cooldown.");
        }

        return "register-verify-otp";
    }

    @PostMapping("/register/verify-otp")
    public String verifyRegistrationOtp(@RequestParam String code,
            @RequestParam String accountType,
            HttpServletRequest request, Model model) {
        HttpSession session = request.getSession(false);
        String activeType = registrationService.activeAccountType(session);
        if (activeType == null) return "redirect:/register?error=challengeExpired";
        if (!activeType.equalsIgnoreCase(accountType)) {
            return "redirect:/register?accountType=" + safeAccountType(accountType) + "&error=activeChallenge";
        }
        RegistrationService.VerificationResult result = registrationService.verifyRegistration(
                session, code);

        activeType = registrationService.activeAccountType(session);
        if (result.status() == RegistrationService.Status.INVALID) {
            if (activeType == null) return "redirect:/register?error=otpExpired";
            model.addAttribute("accountType", activeType);
            model.addAttribute("identifierHint", registrationService.activeIdentifierHint(session));
            model.addAttribute("developmentConsoleEnabled",
                    registrationService.isDevelopmentConsoleEnabled());
            model.addAttribute("errorMessage", "That code is incorrect. "
                    + result.attemptsRemaining() + " attempt(s) remain.");
            return "register-verify-otp";
        }

        if (result.status() == RegistrationService.Status.LOCKED) {
            registrationService.clearRegistrationSession(session);
            return "redirect:/register?error=otpLocked";
        }
        if (result.status() != RegistrationService.Status.SUCCESS || activeType == null) {
            registrationService.clearRegistrationSession(session);
            return "redirect:/register?error=otpExpired";
        }

        // Registration successful - create the account
        RegistrationService.Completion completion = registrationService.completeRegistration(
                session, accountType);

        switch (completion) {
            case SUCCESS:
                // Account created successfully
                return "redirect:/register/success?accountType=" + accountType;
            case EMAIL_EXISTS:
                return "redirect:/register?error=emailExists";
            case MOBILE_EXISTS:
                return "redirect:/register?error=mobileExists";
            case DUPLICATE_REGISTRATION:
                return "redirect:/register?accountType=hospital&error=registrationNumberExists";
            case INVALID:
            case EXPIRED:
            case LOCKED:
                registrationService.clearRegistrationSession(session);
                return "redirect:/register?error=registrationFailed";
            default:
                // Handle any other completion cases
                registrationService.clearRegistrationSession(session);
                return "redirect:/register?error=registrationFailed";
        }
    }

    @PostMapping("/register/verify-otp/resend")
    public String resendRegistrationOtp(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        try {
            String activeType = registrationService.activeAccountType(session);
            RegistrationService.ResendResult result = registrationService.resendRegistrationOtp(session);
            return switch (result.status()) {
                case RegistrationService.ResendStatus.SENT -> "redirect:/register/verify-otp?notice=resent&accountType="
                        + activeType;
                case RegistrationService.ResendStatus.COOLDOWN -> "redirect:/register/verify-otp?notice=cooldown&seconds="
                        + result.secondsRemaining() + "&accountType="
                        + activeType;
                case RegistrationService.ResendStatus.LIMIT_REACHED -> "redirect:/register/verify-otp?notice=limit&accountType="
                        + activeType;
                case RegistrationService.ResendStatus.EXPIRED -> {
                    registrationService.clearRegistrationSession(session);
                    yield "redirect:/register?error=otpExpired";
                }
            };
        } catch (IllegalStateException deliveryUnavailable) {
            registrationService.clearRegistrationSession(request.getSession(false));
            return "redirect:/register?error=otpUnavailable";
        }
    }

    @PostMapping("/register/verify-otp/cancel")
    public String cancelRegistration(HttpServletRequest request) {
        registrationService.clearRegistrationSession(request.getSession(false));
        return "redirect:/login";
    }

    @PostMapping("/register/restart")
    public String restartRegistration(HttpServletRequest request, @RequestParam String accountType) {
        registrationService.clearRegistrationSession(request.getSession(false));
        return "redirect:/register?accountType=" + safeAccountType(accountType);
    }

    private String safeAccountType(String accountType) {
        return "hospital".equalsIgnoreCase(accountType) ? "hospital" : "patient";
    }

    @GetMapping("/register/success")
    public String registrationSuccess(@RequestParam String accountType, Model model) {
        model.addAttribute("accountType", accountType);
        return "register-success";
    }
}

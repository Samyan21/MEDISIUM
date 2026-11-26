package MEDISIUM;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.session.SessionManagementFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new LengthSafeBCryptPasswordEncoder();
    }

    @Bean
    @Profile("!test")
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    @Profile("test")
    public CsrfTokenRepository testCsrfTokenRepository() {
        // Use CookieCsrfTokenRepository in tests to avoid session migration issues with MockMvc
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(OtpChallengeService otpChallengeService) {
        return new SimpleUrlAuthenticationSuccessHandler() {
            @Override
            protected String determineTargetUrl(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
                System.err.println(">>> [TEST-DEBUG] DETERMINE TARGET URL for user: " + authentication.getName() + ", mode: " + request.getParameter("loginMode"));
                String selectedMode = "patient".equalsIgnoreCase(request.getParameter("loginMode"))
                        ? "patient"
                        : "hospital";
                boolean patientAccount = hasAuthority(authentication, "ROLE_PATIENT");
                boolean hospitalAccount = hasAuthority(authentication, "ROLE_HOSPITAL")
                        || hasAuthority(authentication, "ROLE_ADMIN")
                        || hasAuthority(authentication, "ROLE_DOCTOR")
                        || hasAuthority(authentication, "ROLE_RECEPTIONIST");
                boolean modeMatchesAccount = patientAccount && "patient".equals(selectedMode)
                        || hospitalAccount && "hospital".equals(selectedMode);

                System.err.println(">>> [TEST-DEBUG] patientAccount=" + patientAccount + ", hospitalAccount=" + hospitalAccount + ", selectedMode=" + selectedMode + ", modeMatchesAccount=" + modeMatchesAccount + ", authorities=" + authentication.getAuthorities());

                if (modeMatchesAccount) {
                    // Use the existing session (not create a new one). Spring Security's SessionManagementFilter
                    // runs after authentication and will migrate this session to a new ID (session fixation protection),
                    // preserving the challenge attributes we set here.
                    HttpSession session = request.getSession();
                    session.setMaxInactiveInterval(300); // 5 minutes for OTP challenge

                    try {
                        otpChallengeService.issue(session, authentication);
                        String redirectUrl = request.getContextPath() + "/verify-otp";
                        System.err.println(">>> DEBUG: Redirecting to: " + redirectUrl);
                        return redirectUrl;
                    } catch (IllegalStateException deliveryUnavailable) {
                        session.invalidate();
                        return request.getContextPath() + "/login?otpUnavailable";
                    } catch (Exception e) {
                        session.invalidate();
                        e.printStackTrace();
                        return request.getContextPath() + "/login?error=otpIssueFailed";
                    }
                }

                // A valid account submitted through the other portal must not retain an authenticated session.
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                return request.getContextPath() + "/login?error&mode=" + selectedMode;
            }

            @Override
            public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws jakarta.servlet.ServletException, java.io.IOException {
                // Bypass the request cache check in SavedRequestAwareAuthenticationSuccessHandler
                // and always redirect to the determined target URL.
                // This ensures consistent redirect behavior in MockMvc tests.
                String targetUrl = determineTargetUrl(request, response, authentication);
                getRedirectStrategy().sendRedirect(request, response, targetUrl);
            }
        };
    }

    @Bean
    public AuthenticationFailureHandler loginFailureHandler() {
        return (request, response, exception) -> {
            response.setStatus(HttpServletResponse.SC_FOUND);
            response.setHeader("Location", request.getContextPath() + "/login?error");
            response.flushBuffer();
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationSuccessHandler loginSuccessHandler, AuthenticationFailureHandler loginFailureHandler, CsrfTokenRepository csrfTokenRepository) throws Exception {
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .ignoringRequestMatchers("/register/**", "/api/ambulances/requests"))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.ALWAYS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/verify-otp", "/verify-otp/resend", "/verify-otp/cancel", "/forgot-password", "/forgot-password/**", "/register", "/register/**", "/preview.html", "/api/health", "/api/csrf",
                                "/ambulance/request", "/ambulance/track", "/ambulance/track/**",
                                "/css/**", "/js/**", "/images/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/ambulances/requests").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/ambulances/tracking/**").permitAll()
                        // Patient-scoped endpoints
                        .requestMatchers("/patient/**").hasRole("PATIENT")
                        // Doctor-scoped endpoints
                        .requestMatchers("/doctor/**", "/api/doctor/**").hasRole("DOCTOR")
                        // Admin-scoped endpoints
                        .requestMatchers("/admin/**", "/api/admin/**").hasRole("ADMIN")
                        // Staff management endpoints (admin, receptionist, hospital)
                        .requestMatchers("/patients/**").hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL")
                        // Clinical modules - staff management pages
                        .requestMatchers("/medical-records/**", "/prescriptions/**")
                        .hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL", "DOCTOR")
                        .requestMatchers("/appointments/**", "/ambulances", "/ambulances/**", "/ambulance/driver/**")
                        .hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL", "DOCTOR")
                        // API endpoints - staff access
                        .requestMatchers("/api/medical-records/**", "/api/prescriptions/**")
                        .hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL", "DOCTOR")
                        .requestMatchers("/api/appointments/**", "/api/ambulances/**")
                        .hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL", "DOCTOR")
                        .requestMatchers("/api/patients/**", "/api/doctors/**", "/api/departments/**", "/api/billing/**")
                        .hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL")
                        // Billing management - admin/receptionist/hospital only
                        .requestMatchers("/billing/**").hasAnyRole("ADMIN", "RECEPTIONIST", "HOSPITAL")
                        // Dashboard - all authenticated roles (controller handles role-based view)
                        .requestMatchers("/dashboard/**").authenticated()
                        // Reference data - readable by all authenticated roles for browsing
                        .requestMatchers("/doctors/**", "/departments/**").authenticated()
                        // Remaining API endpoints - authenticated
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().authenticated())
                // Configure login with custom success/failure handlers
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(loginSuccessHandler)
                        .failureHandler(loginFailureHandler)
                        .permitAll())
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .permitAll());

        return http.build();
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
    }
}
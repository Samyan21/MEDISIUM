package MEDISIUM;

import jakarta.servlet.http.HttpSession;
import org.springframework.core.env.Environment;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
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
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(OtpChallengeService otpChallengeService) {
        System.err.println(">>> CREATING LOGIN SUCCESS HANDLER BEAN");
        return (request, response, authentication) -> {
            System.err.println(">>> [TEST-DEBUG] LOGIN SUCCESS HANDLER CALLED for user: " + authentication.getName() + ", mode: " + request.getParameter("loginMode"));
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
                // Create a new session for the OTP challenge. Spring Security's SessionManagementFilter
                // will migrate this session to a new ID after authentication (session fixation protection),
                // preserving the challenge attributes.
                HttpSession session = request.getSession(true);
                session.setMaxInactiveInterval(300); // 5 minutes for OTP challenge

                try {
                    otpChallengeService.issue(session, authentication);

                    // Use sendRedirect which commits the response, preventing later filters from overriding it
                    String redirectUrl = request.getContextPath() + "/verify-otp";
                    System.err.println(">>> DEBUG: Sending redirect to: " + redirectUrl);
                    response.sendRedirect(redirectUrl);
                } catch (IllegalStateException deliveryUnavailable) {
                    session.invalidate();
                    response.sendRedirect(request.getContextPath() + "/login?otpUnavailable");
                } catch (Exception e) {
                    // Catch any other exception to prevent it from being converted to a redirect to login
                    session.invalidate();
                    response.sendRedirect(request.getContextPath() + "/login?error=otpIssueFailed");
                    e.printStackTrace();
                }
                return;
            }

            // A valid account submitted through the other portal must not retain an authenticated session.
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            response.sendRedirect(request.getContextPath() + "/login?error&mode=" + selectedMode);
        };
    }

    @Bean
    public AuthenticationFailureHandler loginFailureHandler() {
        return (request, response, exception) -> {
            response.sendRedirect(request.getContextPath() + "/login?error");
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
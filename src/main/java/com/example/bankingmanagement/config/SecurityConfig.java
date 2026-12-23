package com.example.bankingmanagement.config;

import com.example.bankingmanagement.security.JwtAuthenticationFilter;
import com.example.bankingmanagement.security.RateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;

    /**
     * Customer self-service actions. Admins and employees run the bank (staff, customers, approvals,
     * reviews, counter cash, batch jobs, reports) and must not move money, buy products or file
     * requests like a customer. Only the CUSTOMER role may call these.
     */
    private static final String[][] CUSTOMER_ONLY_ACTIONS = {
        {"POST", "/api/transactions/transfer"},
        {"POST", "/api/upi/register"}, {"POST", "/api/upi/pay"},
        {"POST", "/api/external-transfers"},
        {"POST", "/api/bills/pay"},
        {"POST", "/api/standing-instructions"}, {"PATCH", "/api/standing-instructions/*/toggle"},
        {"POST", "/api/beneficiaries"}, {"DELETE", "/api/beneficiaries/*"},
        {"POST", "/api/nominees"}, {"DELETE", "/api/nominees/*"},
        {"POST", "/api/cards"}, {"PATCH", "/api/cards/*/limit"},
        {"POST", "/api/credit-cards"}, {"POST", "/api/credit-cards/*/spend"}, {"POST", "/api/credit-cards/*/pay"},
        {"POST", "/api/loans/apply"}, {"POST", "/api/loans/*/pay-emi"},
        {"POST", "/api/fds"}, {"POST", "/api/fds/*/withdraw"},
        {"POST", "/api/rds"}, {"POST", "/api/rds/*/installment"}, {"POST", "/api/rds/*/withdraw"},
        {"POST", "/api/sips"}, {"POST", "/api/sips/*/installment"}, {"PATCH", "/api/sips/*/status"},
        {"POST", "/api/swps"}, {"POST", "/api/swps/*/payout"}, {"PATCH", "/api/swps/*/status"},
        {"POST", "/api/insurance/policies"}, {"POST", "/api/insurance/policies/*/pay-premium"}, {"POST", "/api/insurance/policies/*/claims"},
        {"POST", "/api/cheques/books"}, {"POST", "/api/cheques/*/stop"},
        {"POST", "/api/forex/buy"}, {"POST", "/api/forex/sell"},
        {"POST", "/api/support/tickets"}
    };

    private static boolean hasAuthority(Authentication auth, String authority) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private static final org.springframework.util.AntPathMatcher PATHS = new org.springframework.util.AntPathMatcher();

    private static boolean isCustomerOnlyAction(jakarta.servlet.http.HttpServletRequest request) {
        for (String[] action : CUSTOMER_ONLY_ACTIONS) {
            if (action[0].equalsIgnoreCase(request.getMethod()) && PATHS.match(action[1], request.getRequestURI())) {
                return true;
            }
        }
        return false;
    }

    @Value("${app.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults());

        if (!securityEnabled) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.accessDeniedHandler((request, response, denied) -> {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                boolean admin = hasAuthority(auth, "ROLE_ADMIN");
                boolean employee = hasAuthority(auth, "ROLE_EMPLOYEE");
                String message;
                if ((admin || employee) && isCustomerOnlyAction(request)) {
                    message = "Bank staff can't use customer banking features. Only customers can do this from their own login.";
                } else if (employee && (request.getRequestURI().startsWith("/api/employees") || request.getRequestURI().startsWith("/api/branches") || request.getRequestURI().startsWith("/api/scheduler"))) {
                    message = "Only the admin can manage branches and employees and run batch jobs.";
                } else if (admin) {
                    message = "Admins don't handle day-to-day bank work. Give an employee the right permission to do this.";
                } else {
                    message = "You don't have permission to do this.";
                }
                response.setStatus(403);
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"" + message + "\"}");
            }))
            .authorizeHttpRequests(auth -> {
                for (String[] action : CUSTOMER_ONLY_ACTIONS) {
                    auth.requestMatchers(HttpMethod.valueOf(action[0]), action[1]).hasRole("CUSTOMER");
                }
            })
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/",
                    "/index.html",
                    "/login.html",
                    "/register.html",
                    "/dashboard.html",
                    "/accounts.html",
                    "/transactions.html",
                    "/customers.html",
                    "/employees.html",
                    "/loans.html",
                    "/investments.html",
                    "/insurance.html",
                    "/cards-beneficiaries.html",
                    "/payments.html",
                    "/services.html",
                    "/approvals.html",
                    "/notifications.html",
                    "/css/**",
                    "/js/**",
                    "/favicon.ico",
                    "/api/public/**",
                    "/api/rates/current",
                    "/api/auth/register",
                    "/api/auth/login",
                    "/api/auth/staff/login",
                    "/api/auth/otp/send",
                    "/api/auth/password-reset",
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/v3/api-docs/**",
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .requestMatchers("/api/auth/2fa").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/customers/me").authenticated()
                .requestMatchers("/api/customers/**").hasAuthority("PERM_MANAGE_CUSTOMERS")
                .requestMatchers("/api/employees/**", "/api/branches/**", "/api/scheduler/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Any local port, so `npm run dev`, `npm run preview` and 127.0.0.1 all work.
        config.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}

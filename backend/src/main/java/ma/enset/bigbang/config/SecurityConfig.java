package ma.enset.bigbang.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import ma.enset.bigbang.auth.AdministratorRepository;
import ma.enset.bigbang.auth.Role;
import ma.enset.bigbang.auth.SessionPrincipal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService userDetailsService(AdministratorRepository repository) {
        return username -> repository.findByUsername(username)
                .map(a -> new SessionPrincipal(a.getId(), a.getUsername(), Role.ADMIN, a.isEnabled(), a.getPasswordHash()))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }
    @Bean AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(users);
        provider.setPasswordEncoder(encoder);
        return new org.springframework.security.authentication.ProviderManager(provider);
    }
    @Bean SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }
    @Bean CsrfTokenRepository csrfTokenRepository() { return new HttpSessionCsrfTokenRepository(); }
    @Bean SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrf)));
    }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contexts,
            CsrfTokenRepository csrf, ObjectMapper mapper, ma.enset.bigbang.participant.ParticipantRepository participants) throws Exception {
        http.addFilterAfter(new ParticipantSessionFilter(participants), org.springframework.security.web.context.SecurityContextHolderFilter.class)
            .securityContext(c -> c.securityContextRepository(contexts))
            .csrf(c -> c.csrfTokenRepository(csrf))
            .formLogin(c -> c.disable()).httpBasic(c -> c.disable()).logout(c -> c.disable())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> error(res, mapper, 401, "Authentication required"))
                .accessDeniedHandler((req, res, ex) -> error(res, mapper, 403, "Access denied")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness", "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/admin/login", "/api/participants/register").permitAll()
                .requestMatchers(HttpMethod.GET, "/ws").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/participants/me", "/api/participants/me/draw", "/api/participants/me/prizes").hasRole("PARTICIPANT")
                .requestMatchers(HttpMethod.GET, "/api/quiz/status", "/api/quiz/me/results", "/api/quiz/questions/*/answer", "/api/quiz/questions/*/feedback").hasRole("PARTICIPANT")
                .requestMatchers(HttpMethod.POST, "/api/quiz/answers").hasRole("PARTICIPANT")
                .requestMatchers(HttpMethod.GET, "/api/draw/current", "/api/wheel/status").hasAnyRole("ADMIN", "PARTICIPANT")
                .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll());
        return http.build();
    }
    public static void error(HttpServletResponse res, ObjectMapper mapper, int status, String message) throws java.io.IOException {
        res.setStatus(status); res.setContentType("application/json");
        mapper.writeValue(res.getOutputStream(), Map.of("status", status, "error", message));
    }
}

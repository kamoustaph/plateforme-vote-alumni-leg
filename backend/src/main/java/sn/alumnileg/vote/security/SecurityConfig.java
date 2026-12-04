package sn.alumnileg.vote.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import sn.alumnileg.vote.repository.AdminUserRepository;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, TokenService tokens,
                                           AdminUserRepository admins) throws Exception {
        http
            .csrf(c -> c.disable()) // API sans cookie : jeton Bearer uniquement
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(h -> h
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .frameOptions(f -> f.deny()))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/api/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/voter/otp/request", "/api/voter/otp/verify").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/admin/auth/login").permitAll()
                .requestMatchers("/api/voter/**").hasRole(TokenService.ROLE_VOTER)
                .requestMatchers("/api/admin/**").hasRole(TokenService.ROLE_ADMIN)
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o
                .jwt(j -> j.decoder(tokens.decoder()).jwtAuthenticationConverter(converter(admins)))
                .authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(HttpStatus.UNAUTHORIZED.value());
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    res.setCharacterEncoding("UTF-8");
                    res.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"Session expirée ou invalide. Merci de vous reconnecter.\"}");
                }))
            .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) -> {
                res.setStatus(HttpStatus.FORBIDDEN.value());
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.setCharacterEncoding("UTF-8");
                res.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"Accès refusé.\"}");
            }));
        return http.build();
    }

    /**
     * Rôle porté par le jeton. Pour un administrateur, le compte doit toujours exister
     * et être actif (un compte désactivé perd l'accès immédiatement).
     */
    private Converter<Jwt, AbstractAuthenticationToken> converter(AdminUserRepository admins) {
        return jwt -> {
            String role = jwt.getClaimAsString(TokenService.ROLE_CLAIM);
            if (TokenService.ROLE_ADMIN.equals(role)) {
                boolean ok = admins.findByUsernameIgnoreCase(jwt.getSubject()).map(a -> a.isActive()).orElse(false);
                if (!ok) throw new InvalidBearerTokenException("Compte administrateur inactif");
            } else if (!TokenService.ROLE_VOTER.equals(role)) {
                throw new InvalidBearerTokenException("Rôle inconnu");
            }
            return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)), jwt.getSubject());
        };
    }
}

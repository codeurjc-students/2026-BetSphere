package es.codeurjc.betsphere.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;

import es.codeurjc.betsphere.security.jwt.JwtRequestFilter;

@Configuration 
@EnableWebSecurity 
public class SecurityConfig {

    private final JwtRequestFilter jwtRequestFilter;

    SecurityConfig(JwtRequestFilter jwtRequestFilter) {
        this.jwtRequestFilter = jwtRequestFilter;
    }
    
    @Bean
    public SecurityFilterChain apiFilterChain(HttpSecurity http) throws Exception {
        var csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieCustomizer(cookie -> cookie.sameSite("Strict"));
        var authEndpoints = PathPatternRequestMatcher.withDefaults().matcher("/api/v1/auth/**");
        http
            // The authentication endpoints manage the session cookie. Other API writes use Bearer tokens.
            .csrf(csrf -> csrf
                .requireCsrfProtectionMatcher(new AndRequestMatcher(CsrfFilter.DEFAULT_CSRF_MATCHER, authEndpoints))
                .csrfTokenRepository(csrfTokens))

            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"error\":\"Authentication required.\"}");
                })
                .accessDeniedHandler((request, response, exception) -> {
                    response.setStatus(HttpStatus.FORBIDDEN.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"error\":\"Access denied.\"}");
                })
            )
            // Don't save sessions
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            
            .authorizeHttpRequests(auth -> auth
                //PUBLIC
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**",
                        "/favicon.svg", "/matchday-pitch.jpg", "/matches", "/match/*", "/team/*",
                        "/sport/*", "/competition/*", "/login", "/register", "/profile", "/history", "/admin").permitAll()
                .requestMatchers("/docs/**", "/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/matches/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/users/").permitAll()       
                .requestMatchers(HttpMethod.GET, "/api/v1/images/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/sports/**").permitAll() 
                .requestMatchers(HttpMethod.GET, "/api/v1/competitions/**").permitAll() 
                .requestMatchers(HttpMethod.GET, "/api/v1/teams/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/images/**").permitAll()
                
                //PRIVATE
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/sports/*/image").hasAuthority("ROLE_ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/competitions/*/image").hasAuthority("ROLE_ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/teams/*/image").hasAuthority("ROLE_ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/sports/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/sports/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/sports/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/competitions/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/competitions/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/competitions/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/teams/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/teams/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/teams/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/matches/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/matches/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/matches/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/images").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/images/**").authenticated()
                //AUTHENTICATED
                .requestMatchers("/api/v1/users/**").authenticated()
                
                .anyRequest().authenticated()
            );

        // JWT filter
        http.addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }


}

package com.affiliateLink.profile.internal.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
// import com.affiliateLink.profile.internal.security.InitialAdminProperties;
import jakarta.servlet.DispatcherType;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Sécurité par méthode ayi method fiha @PreAuthorize bhla had
                      // @EnableMethodSecurity ghadi ipassiha
@EnableConfigurationProperties({ JwtProperties.class, InitialAdminProperties.class })
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
            ProblemDetailAuthenticationEntryPoint authenticationEntryPoint,
            ProblemDetailAccessDeniedHandler accessDeniedHandler) throws Exception {
        return http
                // API stateless sans cookie : pas de CSRF
                .csrf(AbstractHttpConfigurer::disable)// CSRF désactiv
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))// sessions STATELESS
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                // Sans ça, une requête anonyme sur une route protégée renverrait 403 au lieu de
                // 401 et 403 de la chaîne de filtres au format ProblemDetail, comme les autres
                // erreurs
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class)

                // TEMPORAIRE : routes encore ouvertes, fermées route par route avec leurs tests
                .authorizeHttpRequests(auth -> auth
                        // Les erreurs renvoyées vers /error ne doivent pas devenir des 401
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Connexion et renouvellement : pas encore de token, par définition
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/refresh").permitAll()
                        // Inscription
                        .requestMatchers(HttpMethod.POST, "/api/advertisers", "/api/publishers").permitAll()
                        // Lien d'affiliation : un visiteur anonyme clique, sans compte ni token
                        .requestMatchers(HttpMethod.GET, "/api/r/*").permitAll()
                        // Gestion des profils (suspension...) : administrateur seulement
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")// admin/profiles/{id}/status
                        // Tout le reste : un access token valide
                        //actuator
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

//     @Bean
//     AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
//             PasswordEncoder passwordEncoder) {
//         // DaoAuthenticationProvider kaydir check dyale disabled et locked avant
//         // password bash ishef wash isAccountNonLocked, isEnabled, isAccountNonExpired,
//         // aussi bash ma yakhd lwe9t f maches dyale modepass
//         DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);// kayakhed data men
//                                                                                                // userDetailsService li
//                                                                                                // katjib username o
//                                                                                                // password hashed ...
//         // Le statut (PENDING, SUSPENDED) n'est révélé qu'avec le bon mot de passe : sinon un email
//         // et n'importe quel mot de passe suffiraient à savoir si le compte existe et dans quel état.
//         provider.setPreAuthenticationChecks(user -> { });
//         provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());

//         return new ProviderManager(provider); // sift l authenticate() o rje3 exception ola Authentication 3amer b
//                                               // expiration o role
//     }

 @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);          // BCrypt : sans lui, tous les logins échouent
        // Le statut (PENDING, SUSPENDED) n'est révélé qu'avec le bon mot de passe : sinon un email
        // et n'importe quel mot de passe suffiraient à savoir si le compte existe et dans quel état.
        provider.setPreAuthenticationChecks(user -> { });
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return new ProviderManager(provider);
    }
}
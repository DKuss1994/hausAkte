package de.hausakte.identity.adapter.web;

import de.hausakte.identity.application.BenutzerRepository;
import de.hausakte.identity.domain.IdentitaetsFehler;
import de.hausakte.identity.domain.Login;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SicherheitsKonfiguration {

    @Bean
    SecurityFilterChain sicherheitsFilter(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(anfrage -> anfrage
                        .requestMatchers("/login", "/css/**", "/js/**", "/icons/**",
                                "/manifest.webmanifest", "/sw.js", "/actuator/health").permitAll()
                        .requestMatchers("/benutzer/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .formLogin(login -> login.loginPage("/login").defaultSuccessUrl("/", true).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?abgemeldet"))
                .rememberMe(merken -> merken.tokenValiditySeconds(60 * 60 * 24 * 30)
                        .rememberMeParameter("angemeldet-bleiben"));
        return http.build();
    }

    @Bean
    PasswordEncoder passwortKodierer() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // {bcrypt}
    }

    @Bean
    UserDetailsService benutzerDetails(BenutzerRepository benutzer) {
        return name -> {
            try {
                return benutzer.findeNachLogin(new Login(name))
                        .map(b -> User.withUsername(b.login().wert()).password(b.passwortHash())
                                .roles(b.rolle().name()).build())
                        .orElseThrow(() -> new UsernameNotFoundException(name));
            } catch (IdentitaetsFehler ungueltig) {
                throw new UsernameNotFoundException(name);
            }
        };
    }
}

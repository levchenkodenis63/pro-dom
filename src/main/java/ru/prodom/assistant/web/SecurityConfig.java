package ru.prodom.assistant.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/webhooks/**", "/actuator/health").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.ignoringRequestMatchers("/webhooks/**", "/api/**"))
                .formLogin(Customizer.withDefaults())
                .httpBasic(Customizer.withDefaults())   // для примеров curl -u в README (админ-API)
                .logout(Customizer.withDefaults())
                .build();
    }

    @Bean
    UserDetailsService users(WebProperties props) {
        return new InMemoryUserDetailsManager(props.users().stream()
                .map(u -> User.withUsername(u.username())
                        .password(u.password())
                        .roles(u.admin() ? new String[]{"USER", "ADMIN"} : new String[]{"USER"})
                        .build())
                .toList());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}

package io.github.vithoudjuna.backend.identity.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

@Configuration
@EnableWebSecurity
class SecurityConfiguration {

    @Bean
    SecurityFilterChain config(HttpSecurity httpSecurity, ObjectProvider<HttpSecurityCustomizer> customizers) {
        for (HttpSecurityCustomizer candidate : customizers) {
            candidate.customize(httpSecurity);
        }
        return httpSecurity.build();
    }
}

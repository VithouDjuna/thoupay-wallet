package io.github.vithoudjuna.backend.identity.security;

import io.github.vithoudjuna.backend.identity.Role;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;

@Component
class AuthorizedHttpRequestsCustomizer implements HttpSecurityCustomizer {

    static final String[] PUBLIC_ACCESS_API = new String[]{"/actuator/health/**", "/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html"};

    @Override
    public void customize(HttpSecurity httpSecurity) {
        httpSecurity
                .authorizeHttpRequests(registry -> registry
                        .requestMatchers(PUBLIC_ACCESS_API)
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(Role.OPS_ADMIN.name())
                        .anyRequest()
                        .authenticated());
    }
}

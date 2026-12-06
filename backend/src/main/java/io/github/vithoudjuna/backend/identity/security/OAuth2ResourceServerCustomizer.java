package io.github.vithoudjuna.backend.identity.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;

@Component
class OAuth2ResourceServerCustomizer implements HttpSecurityCustomizer {
    private final KeycloakJwtAuthenticationConverter converter;
    private final ProblemDetailAuthenticationEntryPoint problemDetailAuthenticationEntryPoint;

    OAuth2ResourceServerCustomizer(KeycloakJwtAuthenticationConverter converter, ProblemDetailAuthenticationEntryPoint problemDetailAuthenticationEntryPoint) {
        this.converter = converter;
        this.problemDetailAuthenticationEntryPoint = problemDetailAuthenticationEntryPoint;
    }

    @Override
    public void customize(HttpSecurity httpSecurity) {
        httpSecurity.oauth2ResourceServer(configurer -> configurer.jwt(jwtConfigurer -> jwtConfigurer
                        .jwtAuthenticationConverter(converter))
                .authenticationEntryPoint(problemDetailAuthenticationEntryPoint));
    }
}

package io.github.vithoudjuna.backend.identity.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;

@Component
class OAuth2ResourceServerCustomizer implements HttpSecurityCustomizer {
    private final AuthProblemDetailHandler authProblemDetailHandler;
    private final KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter;

    OAuth2ResourceServerCustomizer(AuthProblemDetailHandler authProblemDetailHandler, KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter) {
        this.authProblemDetailHandler = authProblemDetailHandler;
        this.keycloakJwtAuthenticationConverter = keycloakJwtAuthenticationConverter;
    }

    @Override
    public void customize(HttpSecurity httpSecurity) {
        httpSecurity.oauth2ResourceServer(configurer -> configurer.jwt(jwtConfigurer -> jwtConfigurer
                        .jwtAuthenticationConverter(keycloakJwtAuthenticationConverter))
                .authenticationEntryPoint(authProblemDetailHandler)
                .accessDeniedHandler(authProblemDetailHandler));
    }
}

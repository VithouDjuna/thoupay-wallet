package io.github.vithoudjuna.backend.identity.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;

@Component
class OAuth2ResourceServerCustomizer implements HttpSecurityCustomizer {
    private final AuthProblemDetailHandler authProblemDetailHandler;

    OAuth2ResourceServerCustomizer(AuthProblemDetailHandler authProblemDetailHandler) {
        this.authProblemDetailHandler = authProblemDetailHandler;
    }

    @Override
    public void customize(HttpSecurity httpSecurity) {
        httpSecurity.oauth2ResourceServer(configurer -> configurer.jwt(jwtConfigurer -> jwtConfigurer
                        .jwtAuthenticationConverter(new KeycloakJwtAuthenticationConverter()))
                .authenticationEntryPoint(authProblemDetailHandler)
                .accessDeniedHandler(authProblemDetailHandler));
    }
}

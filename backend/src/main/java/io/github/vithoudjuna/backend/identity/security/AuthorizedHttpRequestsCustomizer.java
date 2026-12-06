package io.github.vithoudjuna.backend.identity.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.stereotype.Component;

@Component
class AuthorizedHttpRequestsCustomizer implements HttpSecurityCustomizer {

    @Override
    public void customize(HttpSecurity httpSecurity) {
        httpSecurity
                .authorizeHttpRequests(registry -> registry
                        .requestMatchers(PathPatternRequestMatcher.pathPattern("/actuator/health/**"), PathPatternRequestMatcher.pathPattern("/swagger-ui/**"), PathPatternRequestMatcher.pathPattern("/v3/api-docs/**"))
                        .permitAll()
                        .anyRequest()
                        .authenticated());
    }
}

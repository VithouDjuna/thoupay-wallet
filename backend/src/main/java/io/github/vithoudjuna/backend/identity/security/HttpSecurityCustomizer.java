package io.github.vithoudjuna.backend.identity.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

interface HttpSecurityCustomizer {
    void customize(HttpSecurity httpSecurity);
}

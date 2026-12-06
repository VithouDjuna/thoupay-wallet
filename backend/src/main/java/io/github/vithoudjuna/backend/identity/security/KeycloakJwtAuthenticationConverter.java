package io.github.vithoudjuna.backend.identity.security;

import io.github.vithoudjuna.backend.identity.JwtParameters;
import io.github.vithoudjuna.backend.identity.Role;
import jakarta.annotation.Nonnull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Component
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Logger log = LoggerFactory.getLogger(KeycloakJwtAuthenticationConverter.class);


    @Override
    public AbstractAuthenticationToken convert(@Nonnull Jwt source) {
        Map<String, Object> realmAccess = source.getClaimAsMap(JwtParameters.REALM_ACCESS);

        if (CollectionUtils.isEmpty(realmAccess)
                || !(realmAccess.get(JwtParameters.ROLES) instanceof List<?> realmRoles)) {
            log.atWarn()
                    .addKeyValue("sub", source.getSubject())
                    .log("Jwt has no realm_access.roles, user gets no roles");
            return new JwtAuthenticationToken(source, Collections.emptyList());
        }

        List<GrantedAuthority> authorities = realmRoles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(Role::getRole)
                .filter(Objects::nonNull)
                .map(role -> new SimpleGrantedAuthority(role.getGrantAuthority()))
                .collect(Collectors.toList());

        return new JwtAuthenticationToken(source, authorities);
    }
}

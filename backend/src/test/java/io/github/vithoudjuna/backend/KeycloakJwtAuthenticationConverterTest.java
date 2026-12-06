package io.github.vithoudjuna.backend;

import io.github.vithoudjuna.backend.identity.JwtParameters;
import io.github.vithoudjuna.backend.identity.security.KeycloakJwtAuthenticationConverter;
import io.github.vithoudjuna.backend.support.FullContextTest;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.util.*;

@FullContextTest
class KeycloakJwtAuthenticationConverterTest {
    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    KeycloakJwtAuthenticationConverter authenticationConverter;

    @Test
    void testUserHasRealmRolesClaim() {
        Map<String, List<String>> roles = new HashMap<>();
        roles.put(JwtParameters.ROLES, Arrays.asList("CUSTOMER", "offline_access", "default-roles-thoupay"));

        Jwt jwt = jwtEncoder.encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
                .claim(JwtParameters.REALM_ACCESS, roles)
                .build()));

        AbstractAuthenticationToken authenticationToken = authenticationConverter.convert(jwt);
        Assertions.assertThat(authenticationToken).isNotNull();
        List<String> authorities = authenticationToken.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        Assertions.assertThatList(authorities).contains("ROLE_CUSTOMER");
    }
}

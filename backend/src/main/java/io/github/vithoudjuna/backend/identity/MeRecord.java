package io.github.vithoudjuna.backend.identity;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.StringUtils;

import java.util.List;

public record MeRecord(String sub, String username, List<String> roles) {
    public static MeRecord from(JwtAuthenticationToken jwtAuthenticationToken) {
        Jwt token = jwtAuthenticationToken.getToken();

        String sub = token.getSubject();
        String username = token.getClaim(JwtParameters.PREFERRED_USERNAME);
        List<String> userRoles = jwtAuthenticationToken.getAuthorities()
                .stream()
                .filter(grantedAuthority -> StringUtils.hasText(grantedAuthority.getAuthority()) && grantedAuthority.getAuthority().startsWith(JwtParameters.ROLE_PREFIX))
                .map(grantedAuthority -> grantedAuthority.getAuthority().substring(JwtParameters.ROLE_PREFIX.length()))
                .toList();

        return new MeRecord(sub, username, userRoles);
    }
}

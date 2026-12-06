package io.github.vithoudjuna.backend.identity.security;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

@OpenAPIDefinition(
        info = @Info(title = "Wallet API", version = "1.0"),
        security = @SecurityRequirement(name = "keycloak")
)
@SecurityScheme(type = SecuritySchemeType.OAUTH2, name = "keycloak",
        flows = @OAuthFlows(authorizationCode =
        @OAuthFlow(
                authorizationUrl = "${app.auth.authorization-url}",
                tokenUrl = "${app.auth.token-url}"))
)
public class OpenApiConfiguration {
}

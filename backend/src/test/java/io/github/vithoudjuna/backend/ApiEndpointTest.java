package io.github.vithoudjuna.backend;

import io.github.vithoudjuna.backend.identity.JwtParameters;
import io.github.vithoudjuna.backend.identity.Role;
import io.github.vithoudjuna.backend.support.FullContextTest;
import org.hamcrest.Matchers;
import org.hamcrest.core.StringStartsWith;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.github.vithoudjuna.backend.JwtGenerator.expired;
import static io.github.vithoudjuna.backend.JwtGenerator.notExpired;

@FullContextTest
class ApiEndpointTest {
    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtGenerator jwtGenerator;

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private String issuer;

    @Test
    @DisplayName("GET /v3/api-docs → assert status 200, the content type is JSON, and the body field openapi starts with 3.")
    void testGetApiDocsThenReturnHttpStatus200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(MockMvcResultMatchers.status().is(200))
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.openapi").value(StringStartsWith.startsWith("3.")));
    }

    @Test
    @DisplayName("GET /does-not-exist → assert status 404, Content-Type application/problem+json, and the body has status: 404 and a title")
    void testGetNotFoundApi() throws Exception {
        String accessToken = jwtGenerator.getAccessToken(builder -> builder.expiresAt(notExpired()));

        mockMvc.perform(MockMvcRequestBuilders.get("/does-not-exist").headers(httpHeaders -> httpHeaders.setBearerAuth(accessToken)))
                .andExpect(MockMvcResultMatchers.status().is(404))
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(404))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").exists());
    }

    @Test
    @DisplayName("GET /api/v1/me → assert status 401")
    void testAccessTokenExpired() throws Exception {
        String accessToken = jwtGenerator.getAccessToken(builder -> builder.expiresAt(expired()));
        expectUnauthorized(MockMvcRequestBuilders.get("/api/v1/me").headers(httpHeaders -> httpHeaders.setBearerAuth(accessToken)));
    }

    @Test
    @DisplayName("GET /api/v1/me → assert status 401")
    void testMissingAuthorizationHeaderApi() throws Exception {
        expectUnauthorized(MockMvcRequestBuilders.get("/api/v1/me"));
    }

    @Test
    @DisplayName("GET /api/v1/me -> assert status 200")
    void testMeApi() throws Exception {
        String sub = UUID.randomUUID().toString();
        String username = "test-user";

        String accessToken = jwtGenerator.getAccessToken(builder -> builder.expiresAt(notExpired())
                .subject(sub)
                .claim(JwtParameters.PREFERRED_USERNAME, username)
                .claim(JwtParameters.REALM_ACCESS, Map.of(
                        JwtParameters.ROLES, List.of(Role.CUSTOMER.name(), "offline_access")
                )));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me").headers(httpHeaders -> httpHeaders.setBearerAuth(accessToken)))
                .andExpect(MockMvcResultMatchers.status().is(200))
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.sub").value(sub))
                .andExpect(MockMvcResultMatchers.jsonPath("$.username").value(username))
                .andExpect(MockMvcResultMatchers.jsonPath("$.roles").value(Matchers.contains(Role.CUSTOMER.name())));
    }

    @Test
    @DisplayName("GET /api/v1/me -> assert status 200")
    void testMeApiWithoutRoles() throws Exception {
        String accessToken = jwtGenerator.getActiveToken();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me").headers(httpHeaders -> httpHeaders.setBearerAuth(accessToken)))
                .andExpect(MockMvcResultMatchers.status().is(200))
                .andExpect(MockMvcResultMatchers.jsonPath("$.roles").isArray())
                .andExpect(MockMvcResultMatchers.jsonPath("$.roles").isEmpty());
    }

    @Test
    @DisplayName("testMeApiWithForeignSignature")
    void testMeApiWithForeignSignature() throws Exception {
        JwtEncryptionGenerator unknownJwtGenerator = new JwtEncryptionGenerator(issuer);
        JwtGenerator jwtGenerator = new JwtGenerator(issuer, unknownJwtGenerator.getEncoder());

        String unknownAccessToken = jwtGenerator.getActiveToken();

        expectUnauthorized(MockMvcRequestBuilders.get("/api/v1/me").headers(httpHeaders -> httpHeaders.setBearerAuth(unknownAccessToken)));
    }

    @Test
    void testAdminApiWithCustomerRole() throws Exception {
        String customerRoleToken = jwtGenerator.getAccessToken(builder -> builder.expiresAt(notExpired())
                .claim(JwtParameters.REALM_ACCESS, Map.of(
                        JwtParameters.ROLES, List.of(Role.CUSTOMER.name())
                )));

        expectForbidden(MockMvcRequestBuilders.get("/api/v1/admin/ping").headers(httpHeaders -> httpHeaders.setBearerAuth(customerRoleToken)));
    }

    @Test
    void testMeApiWithWrongIssuer() throws Exception {
        String accessToken = jwtGenerator.getAccessToken(builder -> builder.issuer("http://localhost:8000/realms/other").expiresAt(notExpired()));
        expectUnauthorized(MockMvcRequestBuilders.get("/api/v1/me").headers(httpHeaders -> httpHeaders.setBearerAuth(accessToken)));
    }

    @Test
    void testCorsOrigin() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.options("/api/v1/me")
                .headers(httpHeaders -> {
                    httpHeaders.setOrigin("http://localhost:5173");
                    httpHeaders.setAccessControlRequestMethod(HttpMethod.GET);
                    httpHeaders.setAccessControlRequestHeaders(Collections.singletonList(HttpHeaders.AUTHORIZATION));
                }))
                .andExpect(MockMvcResultMatchers.status().is(200))
                .andExpect(MockMvcResultMatchers.header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    @Test
    void testUnknownOrigin() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.options("/api/v1/me")
                .headers(httpHeaders -> {
                    httpHeaders.setOrigin("http://evil.com");
                    httpHeaders.setAccessControlRequestMethod(HttpMethod.GET);
                    httpHeaders.setAccessControlRequestHeaders(Collections.singletonList(HttpHeaders.AUTHORIZATION));
                }))
                .andExpect(MockMvcResultMatchers.status().is(403))
                .andExpect(MockMvcResultMatchers.header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void testLiveness() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/health/liveness"))
                .andExpect(MockMvcResultMatchers.status().is(200));
    }

    @Test
    void testApiDocs() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(MockMvcResultMatchers.status().is(200))
                .andExpect(MockMvcResultMatchers.jsonPath("$.components.securitySchemes.keycloak.flows.authorizationCode.authorizationUrl")
                        .value(Matchers.endsWith("/protocol/openid-connect/auth")));
    }

    void expectUnauthorized(RequestBuilder requestBuilder) throws Exception {
        mockMvc.perform(requestBuilder)
                .andExpect(MockMvcResultMatchers.status().is(401))
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(401))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("Authentication is required to access this resource."))
                .andExpect(MockMvcResultMatchers.header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }

    void expectForbidden(RequestBuilder requestBuilder) throws Exception {
        mockMvc.perform(requestBuilder)
                .andExpect(MockMvcResultMatchers.status().is(403))
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(403))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("You are not allowed to access this resource."))
                .andExpect(MockMvcResultMatchers.header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }
}

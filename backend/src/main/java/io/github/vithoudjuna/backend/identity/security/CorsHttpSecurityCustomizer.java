package io.github.vithoudjuna.backend.identity.security;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Component
public class CorsHttpSecurityCustomizer implements HttpSecurityCustomizer {

    private final CorsProperties corsProperties;

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    public static final List<String> ALLOW_HEADERS = List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, IDEMPOTENCY_KEY);
    public static final List<String> ALLOW_METHODS = List.of(HttpMethod.POST.toString(), HttpMethod.PUT.toString(), HttpMethod.DELETE.toString(), HttpMethod.GET.toString(), HttpMethod.PATCH.toString());

    public CorsHttpSecurityCustomizer(CorsProperties corsProperties) {
        this.corsProperties = corsProperties;
    }

    @Override
    public void customize(HttpSecurity httpSecurity) {
        List<String> corsAllowedOrigins = corsProperties.getAllowedOrigins();

        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedHeaders(ALLOW_HEADERS);
        corsConfiguration.setAllowedMethods(ALLOW_METHODS);
        corsConfiguration.setAllowedOrigins(corsAllowedOrigins);

        UrlBasedCorsConfigurationSource corsConfigurationSource = new UrlBasedCorsConfigurationSource();
        corsConfigurationSource.registerCorsConfiguration("/api/**", corsConfiguration);

        httpSecurity.cors(httpSecurityCorsConfigurer -> httpSecurityCorsConfigurer
                .configurationSource(corsConfigurationSource));
    }
}

package io.github.vithoudjuna.backend;

import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;

public class JwtGenerator {
    private final String issuer;

    private final NimbusJwtEncoder encoder;


    public JwtGenerator(String issuer, NimbusJwtEncoder encoder) {
        this.issuer = issuer;
        this.encoder = encoder;
    }

    public String getAccessToken(Consumer<JwtClaimsSet.Builder> consumer) {
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder().issuer(issuer);
        consumer.accept(builder);
        return encoder.encode(JwtEncoderParameters.from(builder.build())).getTokenValue();
    }

    public String getActiveToken() {
        return getAccessToken(builder -> builder.expiresAt(notExpired()));
    }

    public static Instant notExpired() {
        return Instant.now().plus(5, ChronoUnit.MINUTES);
    }

    public static Instant expired() {
        return  Instant.now().minus(2, ChronoUnit.MINUTES);
    }
}

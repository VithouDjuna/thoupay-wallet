package io.github.vithoudjuna.backend;

import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

public class JwtEncryptionGenerator {

    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final KeyPair keyPair;


    public JwtEncryptionGenerator(String issuer) throws NoSuchAlgorithmException {
        KeyPair keyPair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        this.keyPair = keyPair;

        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();

        this.encoder = NimbusJwtEncoder.withKeyPair(publicKey, privateKey).build();

        NimbusJwtDecoder nimbusJwtDecoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
        nimbusJwtDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        this.decoder = nimbusJwtDecoder;
    }

    public NimbusJwtEncoder getEncoder() {
        return encoder;
    }

    public NimbusJwtDecoder getDecoder() {
        return decoder;
    }

    public KeyPair getKeyPair() {
        return keyPair;
    }
}

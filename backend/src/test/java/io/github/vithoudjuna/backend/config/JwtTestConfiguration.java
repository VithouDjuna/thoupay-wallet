package io.github.vithoudjuna.backend.config;

import io.github.vithoudjuna.backend.JwtEncryptionGenerator;
import io.github.vithoudjuna.backend.JwtGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.*;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

@TestConfiguration(proxyBeanMethods = false)
public class JwtTestConfiguration {


    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private String issuer;

    @Bean
    public JwtEncryptionGenerator keyPairGenerator() throws NoSuchAlgorithmException {
        return new JwtEncryptionGenerator(issuer);
    }


    @Bean
    public JwtEncoder jwtEncoder(JwtEncryptionGenerator jwtEncryptionGenerator) {
        return jwtEncryptionGenerator.getEncoder();
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtEncryptionGenerator jwtEncryptionGenerator) {
        return jwtEncryptionGenerator.getDecoder();
    }

    @Bean
    public KeyPair keyPair(JwtEncryptionGenerator jwtEncryptionGenerator) {
        return jwtEncryptionGenerator.getKeyPair();
    }

    @Bean
    public JwtGenerator jwtGenerator(JwtEncryptionGenerator jwtEncryptionGenerator) {
        return new JwtGenerator(issuer, jwtEncryptionGenerator.getEncoder());
    }
}

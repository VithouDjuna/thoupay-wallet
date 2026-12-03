package io.github.vithoudjuna.backend;

import io.github.vithoudjuna.backend.support.FullContextTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.vault.VaultContainer;

import static org.assertj.core.api.Assertions.assertThat;

@FullContextTest
@TestPropertySource(properties = "spring.cloud.vault.enabled=true")
class VaultSecretIntegrationTest {

    static final String ROOT_TOKEN = "root-test-token";

    static final VaultContainer<?> VAULT = new VaultContainer<>("hashicorp/vault:2.2.2")
            .withVaultToken(ROOT_TOKEN)
            .withInitCommand(
                    "kv put secret/thoupay-wallet " +
                            "spring.datasource.username=vault-user " +
                            "spring.datasource.password=vault-pass"
            );

    static {
        VAULT.start();
        System.setProperty("spring.cloud.vault.uri", VAULT.getHttpHostAddress());
        System.setProperty("spring.cloud.vault.token", ROOT_TOKEN);
    }

    @Autowired
    Environment environment;

    @Test
    void readsDbUsernameFromVault() {
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("vault-user");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("vault-pass");
    }
}
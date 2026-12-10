package com.arthuurdp.ecommerce.auth.token;

import com.arthuurdp.ecommerce.auth.support.TestKeys;
import com.arthuurdp.ecommerce.auth.token.config.RsaKeyLoader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RsaKeyLoaderTest {
    @Test
    void loadsPemKeyPairWrittenByTestKeys() {
        RSAPublicKey publicKey = RsaKeyLoader.loadPublic(TestKeys.publicKeyPath());
        RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) RsaKeyLoader.loadPrivate(TestKeys.privateKeyPath());

        assertThat(publicKey.getModulus()).isEqualTo(privateKey.getModulus());
    }

    @Test
    void missingFileFailsWithPathInMessage() {
        assertThatThrownBy(() -> RsaKeyLoader.loadPrivate(Path.of("nope", "missing.pem")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing.pem")
                .hasMessageContaining("generate-dev-keys.sh");
    }
}

package it.atelierdauria.utenti.service;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class ArgonPasswordEncoderTest {
    @Test
    void generaHashArgon2idVerificabileDiversoDallaPassword() {
        Argon2PasswordEncoder encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        String password = "Prova-sicura-2026";

        String hash = encoder.encode(password);

        assertThat(hash).startsWith("$argon2id$").isNotEqualTo(password);
        assertThat(encoder.matches(password, hash)).isTrue();
        assertThat(encoder.matches("altra-password", hash)).isFalse();
    }
}

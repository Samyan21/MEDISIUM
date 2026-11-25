package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class LengthSafeBCryptPasswordEncoderTests {
    private final LengthSafeBCryptPasswordEncoder encoder = new LengthSafeBCryptPasswordEncoder();

    @Test
    void hashesAndMatchesTheFull128CharacterPasswordLimit() {
        String password = "A1" + "a".repeat(126);
        String encoded = encoder.encode(password);

        assertNotEquals(password, encoded);
        assertTrue(encoded.startsWith("{bcrypt-sha256-v1}"));
        assertTrue(encoder.matches(password, encoded));
        assertFalse(encoder.matches(password + "x", encoded));
    }

    @Test
    void continuesToMatchExistingUnprefixedBcryptHashes() {
        String legacyPassword = "LegacyStrongPass123";
        String legacyHash = new BCryptPasswordEncoder().encode(legacyPassword);

        assertTrue(encoder.matches(legacyPassword, legacyHash));
        assertFalse(encoder.matches("WrongPassword123", legacyHash));
        assertTrue(encoder.upgradeEncoding(legacyHash));
    }
}

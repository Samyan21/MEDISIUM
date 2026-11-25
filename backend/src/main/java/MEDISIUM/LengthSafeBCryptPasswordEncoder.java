package MEDISIUM;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Uses a fixed-length SHA-256 representation before BCrypt so accepted passwords
 * up to 128 characters are not cut off at BCrypt's 72-byte input limit.
 * Existing unprefixed BCrypt hashes remain verifiable for backward compatibility.
 */
public final class LengthSafeBCryptPasswordEncoder implements PasswordEncoder {
    private static final String PREFIX = "{bcrypt-sha256-v1}";

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

    @Override
    public String encode(CharSequence rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("rawPassword cannot be null");
        }
        return PREFIX + bcrypt.encode(sha256(rawPassword));
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        try {
            if (encodedPassword.startsWith(PREFIX)) {
                return bcrypt.matches(sha256(rawPassword), encodedPassword.substring(PREFIX.length()));
            }
            return bcrypt.matches(rawPassword, encodedPassword);
        } catch (IllegalArgumentException invalidLegacyHashOrUnsupportedLegacyLength) {
            return false;
        }
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        if (encodedPassword == null || !encodedPassword.startsWith(PREFIX)) {
            return true;
        }
        return bcrypt.upgradeEncoding(encodedPassword.substring(PREFIX.length()));
    }

    private String sha256(CharSequence rawPassword) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawPassword.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}

package com.example.life;

import java.util.regex.Pattern;

/**
 * Enterprise Password Security Utility for LifeOS 2.0.
 * Enforces Strong and Ultra Strong password standards across
 * Digital Vault access, Admin Command Deck access, and profile updates.
 */
public final class PasswordSecurityUtil {

    private PasswordSecurityUtil() {}

    /**
     * Standard LifeOS Strong Password Pattern:
     * - Minimum 6 characters
     * - At least one lowercase letter
     * - At least one number
     * - At least one special symbol
     */
    public static final Pattern STRONG_PASSWORD_PATTERN =
            Pattern.compile("^(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{6,}$");

    /**
     * Determines whether a raw password qualifies as Strong or Ultra Strong.
     * Returns true if:
     * 1. Matches standard strong pattern (>= 6 chars, lowercase, digit, special character).
     * 2. Matches ultra strong / complex passphrase pattern (>= 8 chars with mixed case and digits).
     * Returns false for all weak passwords (short, numeric-only, alpha-only, or lacking complexity).
     */
    public static boolean isStrongOrUltraStrong(String pwd) {
        if (pwd == null) {
            return false;
        }
        String clean = pwd.trim();
        if (clean.length() < 6) {
            return false;
        }
        // Direct pattern match for LifeOS Strong standard
        if (STRONG_PASSWORD_PATTERN.matcher(clean).matches()) {
            return true;
        }
        // Extended multi-character set entropy check
        boolean hasLower = clean.chars().anyMatch(Character::isLowerCase);
        boolean hasUpper = clean.chars().anyMatch(Character::isUpperCase);
        boolean hasDigit = clean.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = clean.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch));

        // Ultra Strong passphrase: >= 8 characters with upper, lower, and digits
        if (clean.length() >= 8 && hasLower && hasUpper && hasDigit) {
            return true;
        }
        // Strong with special: >= 6 characters with lower, digits, and symbols
        if (clean.length() >= 6 && hasLower && hasDigit && hasSpecial) {
            return true;
        }
        return false;
    }
}

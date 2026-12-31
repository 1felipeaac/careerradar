package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic SHA-256 job deduplication fingerprint (64 lowercase hex characters).
 */
public record JobFingerprint(String value) {

    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    public JobFingerprint {
        if (value == null || value.isBlank()) {
            throw new InvalidDomainValueException("JobFingerprint must not be null or blank");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (!SHA256_HEX_PATTERN.matcher(value).matches()) {
            throw new InvalidDomainValueException("JobFingerprint must be a valid 64-character SHA-256 hex string");
        }
    }

    public static JobFingerprint of(String sha256Hex) {
        return new JobFingerprint(sha256Hex);
    }

    public static JobFingerprint generate(String source, String company, String title, String externalKey) {
        if (source == null || source.isBlank()) {
            throw new InvalidDomainValueException("Source must not be null or blank when generating JobFingerprint");
        }
        if (company == null || company.isBlank()) {
            throw new InvalidDomainValueException("Company must not be null or blank when generating JobFingerprint");
        }
        if (title == null || title.isBlank()) {
            throw new InvalidDomainValueException("Title must not be null or blank when generating JobFingerprint");
        }
        if (externalKey == null || externalKey.isBlank()) {
            throw new InvalidDomainValueException("External key must not be null or blank when generating JobFingerprint");
        }

        String canonical = String.join("|",
                normalize(source),
                normalize(company),
                normalize(title),
                normalize(externalKey)
        );
        return new JobFingerprint(sha256Hex(canonical));
    }

    private static String normalize(String input) {
        return MULTI_WHITESPACE.matcher(input.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available in JVM", ex);
        }
    }
}

package exception;

import java.io.Serial;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Domain exception thrown when user input, serialized records, or pillar state
 * violate validation rules within {@code PrimeSelf}.
 *
 * <p>Supports structured diagnostic fields—such as a machine-readable {@link ErrorCode},
 * the offending {@code fieldName}, a sanitized representation of the rejected value,
 * contextual key-value metadata, and a user-friendly remediation hint—while preserving
 * standard checked {@link Exception} behavior across models, services, and UI dialogs.</p>
 */
public class InvalidDataException extends Exception {

    @Serial
    private static final long serialVersionUID = 2L;

    /**
     * Categorized validation failure codes for consistent logging, UI feedback,
     * and programmatic handling across PrimeSelf layers.
     */
    public enum ErrorCode {
        GENERAL_INVALID("VAL_000", "Invalid Data", "Check the entered value and try again."),
        NULL_OR_BLANK("VAL_001", "Missing Value", "Provide a non-empty value before continuing."),
        OUT_OF_RANGE("VAL_002", "Out of Allowed Range", "Enter a value within the permitted bounds."),
        INVALID_FORMAT("VAL_003", "Invalid Format", "Match the expected text, numeric, or date format."),
        INVALID_STATE("VAL_004", "Invalid State", "Ensure prerequisites and current state allow this operation."),
        CORRUPTED_STORAGE("VAL_005", "Corrupted Record", "Verify the saved data line or reset to valid defaults.");

        private final String code;
        private final String title;
        private final String defaultHint;

        ErrorCode(String code, String title, String defaultHint) {
            this.code = code;
            this.title = title;
            this.defaultHint = defaultHint;
        }

        public String getCode() {
            return code;
        }

        public String getTitle() {
            return title;
        }

        public String getDefaultHint() {
            return defaultHint;
        }
    }

    private final ErrorCode errorCode;
    private final String fieldName;
    private final String rejectedValue;
    private final String remediationHint;
    private final Instant occurredAt;
    private final Map<String, String> contextDetails;

    public InvalidDataException(String message) {
        this(
                ErrorCode.GENERAL_INVALID,
                message,
                null,
                null,
                ErrorCode.GENERAL_INVALID.getDefaultHint(),
                null,
                Collections.emptyMap()
        );
    }

    public InvalidDataException(String message, Throwable cause) {
        this(
                ErrorCode.GENERAL_INVALID,
                message,
                null,
                null,
                ErrorCode.GENERAL_INVALID.getDefaultHint(),
                cause,
                Collections.emptyMap()
        );
    }

    public InvalidDataException(ErrorCode errorCode, String message) {
        this(
                errorCode,
                message,
                null,
                null,
                (errorCode != null ? errorCode.getDefaultHint() : ErrorCode.GENERAL_INVALID.getDefaultHint()),
                null,
                Collections.emptyMap()
        );
    }

    public InvalidDataException(
            ErrorCode errorCode,
            String message,
            String fieldName,
            Object rejectedValue,
            String remediationHint
    ) {
        this(errorCode, message, fieldName, rejectedValue, remediationHint, null, Collections.emptyMap());
    }

    public InvalidDataException(
            ErrorCode errorCode,
            String message,
            String fieldName,
            Object rejectedValue,
            String remediationHint,
            Throwable cause,
            Map<String, String> contextDetails
    ) {
        super(resolveMessage(message, errorCode), cause);
        this.errorCode = errorCode != null ? errorCode : ErrorCode.GENERAL_INVALID;
        this.fieldName = normalizeBlankToNull(fieldName);
        this.rejectedValue = sanitizeRejectedValue(rejectedValue);
        this.remediationHint = (remediationHint == null || remediationHint.isBlank())
                ? this.errorCode.getDefaultHint()
                : remediationHint.trim();
        this.occurredAt = Instant.now();

        if (contextDetails == null || contextDetails.isEmpty()) {
            this.contextDetails = Collections.emptyMap();
        } else {
            Map<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : contextDetails.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank()) {
                    copy.put(entry.getKey().trim(), entry.getValue() == null ? "" : entry.getValue().trim());
                }
            }
            this.contextDetails = Collections.unmodifiableMap(copy);
        }
    }

    // -------------------------------------------------------------------------
    // Factory Helpers for Common Validation Cases
    // -------------------------------------------------------------------------

    public static InvalidDataException nullOrBlank(String fieldName, String customMessage) {
        String msg = (customMessage != null && !customMessage.isBlank())
                ? customMessage.trim()
                : "Value for '" + safeField(fieldName) + "' must not be null or blank.";
        return new InvalidDataException(
                ErrorCode.NULL_OR_BLANK,
                msg,
                fieldName,
                "<blank>",
                ErrorCode.NULL_OR_BLANK.getDefaultHint()
        );
    }

    public static InvalidDataException outOfRange(
            String fieldName,
            Number value,
            Number minInclusive,
            Number maxInclusive,
            String unit
    ) {
        String unitSuffix = (unit == null || unit.isBlank()) ? "" : " " + unit.trim();
        String msg = String.format(
                Locale.ROOT,
                "%s (%s%s) must be between %s%s and %s%s.",
                capitalizeField(fieldName),
                value,
                unitSuffix,
                minInclusive,
                unitSuffix,
                maxInclusive,
                unitSuffix
        );
        String hint = String.format(
                Locale.ROOT,
                "Enter a %s from %s to %s%s.",
                safeField(fieldName),
                minInclusive,
                maxInclusive,
                unitSuffix
        );
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("minInclusive", String.valueOf(minInclusive));
        meta.put("maxInclusive", String.valueOf(maxInclusive));
        if (unit != null && !unit.isBlank()) {
            meta.put("unit", unit.trim());
        }
        return new InvalidDataException(ErrorCode.OUT_OF_RANGE, msg, fieldName, value, hint, null, meta);
    }

    public static InvalidDataException invalidFormat(
            String fieldName,
            Object rejectedValue,
            String expectedFormat,
            Throwable cause
    ) {
        String formatDesc = (expectedFormat == null || expectedFormat.isBlank())
                ? "a valid format"
                : expectedFormat.trim();
        String msg = String.format(
                Locale.ROOT,
                "Invalid value for %s; expected %s.",
                safeField(fieldName),
                formatDesc
        );
        String hint = "Provide " + formatDesc + " for " + safeField(fieldName) + ".";
        return new InvalidDataException(ErrorCode.INVALID_FORMAT, msg, fieldName, rejectedValue, hint, cause, null);
    }

    public static InvalidDataException invalidState(String fieldName, String message, String remediationHint) {
        return new InvalidDataException(ErrorCode.INVALID_STATE, message, fieldName, null, remediationHint);
    }

    public static InvalidDataException corruptedStorage(String sourceName, String message, Throwable cause) {
        Map<String, String> meta = new LinkedHashMap<>();
        if (sourceName != null && !sourceName.isBlank()) {
            meta.put("source", sourceName.trim());
        }
        return new InvalidDataException(
                ErrorCode.CORRUPTED_STORAGE,
                message,
                sourceName,
                null,
                ErrorCode.CORRUPTED_STORAGE.getDefaultHint(),
                cause,
                meta
        );
    }

    // -------------------------------------------------------------------------
    // Fluent Metadata Builder & Accessors
    // -------------------------------------------------------------------------

    public InvalidDataException withContext(String key, String value) {
        if (key == null || key.isBlank()) {
            return this;
        }
        Map<String, String> merged = new LinkedHashMap<>(this.contextDetails);
        merged.put(key.trim(), value == null ? "" : value.trim());
        return new InvalidDataException(
                this.errorCode,
                this.getMessage(),
                this.fieldName,
                this.rejectedValue,
                this.remediationHint,
                this.getCause(),
                merged
        );
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getFieldName() {
        return fieldName;
    }

    public String getRejectedValue() {
        return rejectedValue;
    }

    public String getRemediationHint() {
        return remediationHint;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Map<String, String> getContextDetails() {
        return contextDetails;
    }

    /**
     * Produces a concise user-facing message combining the error explanation and
     * remediation advice, suitable for Swing dialogs or status banners.
     */
    public String toUserMessage() {
        String base = getMessage() != null ? getMessage() : errorCode.getTitle();
        if (remediationHint == null || remediationHint.isBlank() || base.contains(remediationHint)) {
            return base;
        }
        return base + " " + remediationHint;
    }

    /**
     * Produces a structured diagnostic string for logs and troubleshooting.
     */
    public String toDiagnosticString() {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(errorCode.getCode()).append(" - ").append(errorCode.getTitle()).append("] ");
        sb.append(getMessage());
        if (fieldName != null) {
            sb.append(" | field=").append(fieldName);
        }
        if (rejectedValue != null) {
            sb.append(" | value=").append(rejectedValue);
        }
        if (!contextDetails.isEmpty()) {
            sb.append(" | context=").append(contextDetails);
        }
        sb.append(" | hint=").append(remediationHint);
        sb.append(" | at=").append(occurredAt);
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Internal Sanitization & Formatting Helpers
    // -------------------------------------------------------------------------

    private static String resolveMessage(String message, ErrorCode code) {
        if (message != null && !message.isBlank()) {
            return message.trim();
        }
        ErrorCode effective = code != null ? code : ErrorCode.GENERAL_INVALID;
        return effective.getTitle() + ": " + effective.getDefaultHint();
    }

    private static String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String sanitizeRejectedValue(Object value) {
        if (value == null) {
            return null;
        }
        String raw = String.valueOf(value)
                .replace("\r", " ")
                .replace("\n", " ")
                .trim();
        if (raw.length() > 120) {
            return raw.substring(0, 117) + "...";
        }
        return raw;
    }

    private static String safeField(String fieldName) {
        String norm = normalizeBlankToNull(fieldName);
        return norm != null ? norm : "input";
    }

    private static String capitalizeField(String fieldName) {
        String safe = safeField(fieldName);
        if (safe.isEmpty()) {
            return "Value";
        }
        return Character.toUpperCase(safe.charAt(0)) + safe.substring(1);
    }

    @Override
    public String toString() {
        return "InvalidDataException{" +
                "code=" + errorCode.getCode() +
                ", field='" + fieldName + '\'' +
                ", rejectedValue='" + rejectedValue + '\'' +
                ", message='" + getMessage() + '\'' +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof InvalidDataException that)) return false;
        return errorCode == that.errorCode
                && Objects.equals(getMessage(), that.getMessage())
                && Objects.equals(fieldName, that.fieldName)
                && Objects.equals(rejectedValue, that.rejectedValue);
    }

    @Override
    public int hashCode() {
        return Objects.hash(errorCode, getMessage(), fieldName, rejectedValue);
    }
}
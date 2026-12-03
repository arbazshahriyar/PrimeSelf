package exception;

import java.io.Serial;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Domain exception thrown when weekly cycle operations—such as finalizing a week,
 * advancing to the next week, validating week numbers, or reading/archiving weekly
 * history records—encounter an invalid cycle state or rule violation in {@code PrimeSelf}.
 *
 * <p>Preserves standard checked {@link Exception} behavior while exposing structured
 * metadata including a {@link CycleErrorCode}, the affected {@code weekNumber},
 * cycle phase/state context, a remediation hint, and user-ready or diagnostic
 * message formatters.</p>
 */
public class WeeklyCycleException extends Exception {

    @Serial
    private static final long serialVersionUID = 2L;

    /**
     * Categorized weekly cycle failure codes for consistent handling across
     * {@code PrimeSelfService}, {@code StorageManager}, and {@code PrimeSelfFrame}.
     */
    public enum CycleErrorCode {
        GENERAL_CYCLE_ERROR("CYC_000", "Weekly Cycle Error", "Review the current weekly cycle state and try again."),
        INVALID_WEEK_NUMBER("CYC_001", "Invalid Week Number", "Ensure the week number is a positive integer within valid bounds."),
        CYCLE_NOT_READY("CYC_002", "Cycle Not Ready", "Complete or verify current week entries before finalizing."),
        CYCLE_ALREADY_FINALIZED("CYC_003", "Week Already Finalized", "This weekly cycle has already been archived; continue in the active week."),
        ARCHIVE_FAILURE("CYC_004", "Archive Operation Failed", "Verify storage permissions and archived record integrity before retrying."),
        TRANSITION_CONFLICT("CYC_005", "Week Transition Conflict", "Check active week state and history sequence before advancing weeks.");

        private final String code;
        private final String title;
        private final String defaultHint;

        CycleErrorCode(String code, String title, String defaultHint) {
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

    private final CycleErrorCode errorCode;
    private final Integer weekNumber;
    private final String cyclePhase;
    private final String remediationHint;
    private final Instant occurredAt;
    private final Map<String, String> cycleMetadata;

    public WeeklyCycleException(String message) {
        this(
                CycleErrorCode.GENERAL_CYCLE_ERROR,
                message,
                null,
                null,
                CycleErrorCode.GENERAL_CYCLE_ERROR.getDefaultHint(),
                null,
                Collections.emptyMap()
        );
    }

    public WeeklyCycleException(String message, Throwable cause) {
        this(
                CycleErrorCode.GENERAL_CYCLE_ERROR,
                message,
                null,
                null,
                CycleErrorCode.GENERAL_CYCLE_ERROR.getDefaultHint(),
                cause,
                Collections.emptyMap()
        );
    }

    public WeeklyCycleException(CycleErrorCode errorCode, String message) {
        this(
                errorCode,
                message,
                null,
                null,
                (errorCode != null ? errorCode.getDefaultHint() : CycleErrorCode.GENERAL_CYCLE_ERROR.getDefaultHint()),
                null,
                Collections.emptyMap()
        );
    }

    public WeeklyCycleException(
            CycleErrorCode errorCode,
            String message,
            Integer weekNumber,
            String cyclePhase,
            String remediationHint
    ) {
        this(errorCode, message, weekNumber, cyclePhase, remediationHint, null, Collections.emptyMap());
    }

    public WeeklyCycleException(
            CycleErrorCode errorCode,
            String message,
            Integer weekNumber,
            String cyclePhase,
            String remediationHint,
            Throwable cause,
            Map<String, String> cycleMetadata
    ) {
        super(resolveMessage(message, errorCode, weekNumber), cause);
        this.errorCode = errorCode != null ? errorCode : CycleErrorCode.GENERAL_CYCLE_ERROR;
        this.weekNumber = weekNumber;
        this.cyclePhase = normalizeBlankToNull(cyclePhase);
        this.remediationHint = (remediationHint == null || remediationHint.isBlank())
                ? this.errorCode.getDefaultHint()
                : remediationHint.trim();
        this.occurredAt = Instant.now();

        if (cycleMetadata == null || cycleMetadata.isEmpty()) {
            this.cycleMetadata = Collections.emptyMap();
        } else {
            Map<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : cycleMetadata.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank()) {
                    copy.put(entry.getKey().trim(), entry.getValue() == null ? "" : entry.getValue().trim());
                }
            }
            this.cycleMetadata = Collections.unmodifiableMap(copy);
        }
    }

    // -------------------------------------------------------------------------
    // Factory Helpers for Common Weekly Cycle Scenarios
    // -------------------------------------------------------------------------

    public static WeeklyCycleException invalidWeekNumber(int weekNumber, int minWeek, int maxWeek) {
        String msg = String.format(
                Locale.ROOT,
                "Week number %d is outside the valid range (%d to %d).",
                weekNumber,
                minWeek,
                maxWeek
        );
        String hint = String.format(
                Locale.ROOT,
                "Use a week number between %d and %d.",
                minWeek,
                maxWeek
        );
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("minWeek", Integer.toString(minWeek));
        meta.put("maxWeek", Integer.toString(maxWeek));
        return new WeeklyCycleException(
                CycleErrorCode.INVALID_WEEK_NUMBER,
                msg,
                weekNumber,
                "VALIDATION",
                hint,
                null,
                meta
        );
    }

    public static WeeklyCycleException cycleNotReady(int weekNumber, String reason, String remediationHint) {
        String msg = (reason != null && !reason.isBlank())
                ? "Week " + weekNumber + " cannot be finalized: " + reason.trim()
                : "Week " + weekNumber + " is not ready for finalization.";
        String hint = (remediationHint != null && !remediationHint.isBlank())
                ? remediationHint.trim()
                : CycleErrorCode.CYCLE_NOT_READY.getDefaultHint();
        return new WeeklyCycleException(
                CycleErrorCode.CYCLE_NOT_READY,
                msg,
                weekNumber,
                "FINALIZATION",
                hint
        );
    }

    public static WeeklyCycleException alreadyFinalized(int weekNumber) {
        String msg = "Week " + weekNumber + " has already been finalized and archived.";
        return new WeeklyCycleException(
                CycleErrorCode.CYCLE_ALREADY_FINALIZED,
                msg,
                weekNumber,
                "ARCHIVE",
                CycleErrorCode.CYCLE_ALREADY_FINALIZED.getDefaultHint()
        );
    }

    public static WeeklyCycleException archiveFailure(int weekNumber, String detail, Throwable cause) {
        String msg = (detail != null && !detail.isBlank())
                ? "Failed to archive Week " + weekNumber + ": " + detail.trim()
                : "Failed to archive Week " + weekNumber + " history record.";
        return new WeeklyCycleException(
                CycleErrorCode.ARCHIVE_FAILURE,
                msg,
                weekNumber,
                "PERSISTENCE",
                CycleErrorCode.ARCHIVE_FAILURE.getDefaultHint(),
                cause,
                null
        );
    }

    public static WeeklyCycleException transitionConflict(int currentWeek, int nextWeek, String reason) {
        String baseReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Cannot transition from Week " + currentWeek + " to Week " + nextWeek + ".";
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("currentWeek", Integer.toString(currentWeek));
        meta.put("nextWeek", Integer.toString(nextWeek));
        return new WeeklyCycleException(
                CycleErrorCode.TRANSITION_CONFLICT,
                baseReason,
                currentWeek,
                "TRANSITION",
                CycleErrorCode.TRANSITION_CONFLICT.getDefaultHint(),
                null,
                meta
        );
    }

    // -------------------------------------------------------------------------
    // Fluent Metadata Builder & Accessors
    // -------------------------------------------------------------------------

    public WeeklyCycleException withMetadata(String key, String value) {
        if (key == null || key.isBlank()) {
            return this;
        }
        Map<String, String> merged = new LinkedHashMap<>(this.cycleMetadata);
        merged.put(key.trim(), value == null ? "" : value.trim());
        return new WeeklyCycleException(
                this.errorCode,
                this.getMessage(),
                this.weekNumber,
                this.cyclePhase,
                this.remediationHint,
                this.getCause(),
                merged
        );
    }

    public CycleErrorCode getErrorCode() {
        return errorCode;
    }

    public Integer getWeekNumber() {
        return weekNumber;
    }

    public String getCyclePhase() {
        return cyclePhase;
    }

    public String getRemediationHint() {
        return remediationHint;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Map<String, String> getCycleMetadata() {
        return cycleMetadata;
    }

    /**
     * Returns a concise message suitable for UI warning dialogs.
     */
    public String toUserMessage() {
        String base = getMessage() != null ? getMessage() : errorCode.getTitle();
        if (remediationHint == null || remediationHint.isBlank() || base.contains(remediationHint)) {
            return base;
        }
        return base + " " + remediationHint;
    }

    /**
     * Returns a detailed diagnostic representation for logs and debugging.
     */
    public String toDiagnosticString() {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(errorCode.getCode()).append(" - ").append(errorCode.getTitle()).append("] ");
        sb.append(getMessage());
        if (weekNumber != null) {
            sb.append(" | week=").append(weekNumber);
        }
        if (cyclePhase != null) {
            sb.append(" | phase=").append(cyclePhase);
        }
        if (!cycleMetadata.isEmpty()) {
            sb.append(" | meta=").append(cycleMetadata);
        }
        sb.append(" | hint=").append(remediationHint);
        sb.append(" | at=").append(occurredAt);
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Internal Formatting Helpers
    // -------------------------------------------------------------------------

    private static String resolveMessage(String message, CycleErrorCode code, Integer weekNumber) {
        if (message != null && !message.isBlank()) {
            return message.trim();
        }
        CycleErrorCode effective = code != null ? code : CycleErrorCode.GENERAL_CYCLE_ERROR;
        if (weekNumber != null) {
            return effective.getTitle() + " (Week " + weekNumber + "): " + effective.getDefaultHint();
        }
        return effective.getTitle() + ": " + effective.getDefaultHint();
    }

    private static String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    @Override
    public String toString() {
        return "WeeklyCycleException{" +
                "code=" + errorCode.getCode() +
                ", week=" + weekNumber +
                ", phase='" + cyclePhase + '\'' +
                ", message='" + getMessage() + '\'' +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WeeklyCycleException that)) return false;
        return errorCode == that.errorCode
                && Objects.equals(getMessage(), that.getMessage())
                && Objects.equals(weekNumber, that.weekNumber)
                && Objects.equals(cyclePhase, that.cyclePhase);
    }

    @Override
    public int hashCode() {
        return Objects.hash(errorCode, getMessage(), weekNumber, cyclePhase);
    }
}
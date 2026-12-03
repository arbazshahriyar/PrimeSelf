package model;

import exception.InvalidDataException;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/**
 * Abstract base class for discipline pillars in {@code PrimeSelf}.
 *
 * <p>Implements {@link Trackable} and manages shared identity metadata, weekly
 * target and current progress values, consecutive active day streaks, bounded
 * 25.0-point weekly scoring, audit timestamps, and validation via
 * {@link InvalidDataException}.</p>
 */
public abstract class Pillar implements Trackable, Serializable {

    private static final long serialVersionUID = 2L;

    public static final double MAX_PILLAR_SCORE = 25.0;
    public static final double MIN_TARGET_VALUE = 0.5;
    public static final double MAX_TARGET_VALUE = 10_000.0;
    public static final double MIN_CURRENT_VALUE = 0.0;
    public static final double MAX_CURRENT_VALUE = 50_000.0;
    public static final int MAX_STREAK_DAYS = 3_650;

    private final String pillarCode;
    private final String displayName;
    private final String motto;
    private final Instant createdAt;

    private double targetValue;
    private double currentValue;
    private int streakDays;
    private int bestStreakDays;
    private LocalDate lastStreakUpdateDate;
    private Instant lastUpdatedAt;

    /**
     * Creates a new pillar with explicit target, current progress, and streak values.
     *
     * @param pillarCode    short uppercase identifier (e.g., {@code "FITNESS"})
     * @param displayName   human-readable pillar name (e.g., {@code "Fitness"})
     * @param motto         short domain subtitle (e.g., {@code "Body & Vitality"})
     * @param targetValue   weekly target value (must be positive)
     * @param currentValue  initial weekly progress value (must be non-negative)
     * @param streakDays    initial streak count in days (must be non-negative)
     * @throws InvalidDataException when identity strings or numeric values violate bounds
     */
    protected Pillar(
            String pillarCode,
            String displayName,
            String motto,
            double targetValue,
            double currentValue,
            int streakDays
    ) throws InvalidDataException {
        if (pillarCode == null || pillarCode.isBlank()) {
            throw InvalidDataException.nullOrBlank("pillarCode", "Pillar code must not be blank.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw InvalidDataException.nullOrBlank("displayName", "Pillar display name must not be blank.");
        }
        if (motto == null || motto.isBlank()) {
            throw InvalidDataException.nullOrBlank("motto", "Pillar motto must not be blank.");
        }

        validateTarget(targetValue);
        validateCurrent(currentValue);
        validateStreak(streakDays);

        this.pillarCode = pillarCode.trim().toUpperCase(Locale.ROOT);
        this.displayName = displayName.trim();
        this.motto = motto.trim();
        this.targetValue = round2(targetValue);
        this.currentValue = round2(currentValue);
        this.streakDays = streakDays;
        this.bestStreakDays = streakDays;
        this.lastStreakUpdateDate = streakDays > 0 ? LocalDate.now() : null;
        this.createdAt = Instant.now();
        this.lastUpdatedAt = this.createdAt;
    }

    // -------------------------------------------------------------------------
    // Identity & Audit Accessors
    // -------------------------------------------------------------------------

    @Override
    public String getPillarCode() {
        return pillarCode;
    }

    @Override
    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String getMotto() {
        return motto;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUpdatedAt() {
        return lastUpdatedAt;
    }

    public int getBestStreakDays() {
        return bestStreakDays;
    }

    public LocalDate getLastStreakUpdateDate() {
        return lastStreakUpdateDate;
    }

    protected void touchUpdatedAt() {
        this.lastUpdatedAt = Instant.now();
    }

    // -------------------------------------------------------------------------
    // Target, Current Value & Progress Operations
    // -------------------------------------------------------------------------

    @Override
    public double getTargetValue() {
        return targetValue;
    }

    @Override
    public void setTargetValue(double targetValue) throws InvalidDataException {
        validateTarget(targetValue);
        this.targetValue = round2(targetValue);
        touchUpdatedAt();
    }

    @Override
    public double getCurrentValue() {
        return currentValue;
    }

    @Override
    public void setCurrentValue(double currentValue) throws InvalidDataException {
        validateCurrent(currentValue);
        this.currentValue = round2(currentValue);
        touchUpdatedAt();
    }

    @Override
    public void addProgress(double delta) throws InvalidDataException {
        if (Double.isNaN(delta) || Double.isInfinite(delta) || delta <= 0.0) {
            throw InvalidDataException.outOfRange(
                    displayName + " progress increment",
                    delta,
                    0.01,
                    MAX_CURRENT_VALUE,
                    getUnitLabel()
            );
        }
        double nextValue = this.currentValue + delta;
        validateCurrent(nextValue);
        this.currentValue = round2(nextValue);
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Streak & Weekly Cycle Operations
    // -------------------------------------------------------------------------

    @Override
    public int getStreakDays() {
        return streakDays;
    }

    @Override
    public void setStreakDays(int streakDays) throws InvalidDataException {
        validateStreak(streakDays);
        this.streakDays = streakDays;
        if (this.streakDays > this.bestStreakDays) {
            this.bestStreakDays = this.streakDays;
        }
        if (this.streakDays > 0 && this.lastStreakUpdateDate == null) {
            this.lastStreakUpdateDate = LocalDate.now();
        } else if (this.streakDays == 0) {
            this.lastStreakUpdateDate = null;
        }
        touchUpdatedAt();
    }

    @Override
    public void incrementStreak() {
        LocalDate today = LocalDate.now();
        if (lastStreakUpdateDate == null) {
            streakDays = Math.min(MAX_STREAK_DAYS, Math.max(1, streakDays + 1));
            lastStreakUpdateDate = today;
        } else if (!lastStreakUpdateDate.equals(today)) {
            streakDays = Math.min(MAX_STREAK_DAYS, streakDays + 1);
            lastStreakUpdateDate = today;
        } else if (streakDays == 0) {
            streakDays = 1;
        }

        if (streakDays > bestStreakDays) {
            bestStreakDays = streakDays;
        }
        touchUpdatedAt();
    }

    @Override
    public void resetWeeklyProgress() {
        this.currentValue = 0.0;
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Scoring & Formatting Helpers
    // -------------------------------------------------------------------------

    /**
     * Default 25.0-point score calculation based on weekly target completion ratio
     * plus a modest consistency bonus (up to 2.0 points) for active streaks.
     * Subclasses may override this for domain-specific scoring rules.
     */
    @Override
    public double calculateScoreOutOf25() {
        double ratio = getCompletionRatio();
        double basePoints = ratio * (MAX_PILLAR_SCORE - 2.0);
        double streakBonus = Math.min(2.0, streakDays * 0.25);
        double total = clamp(basePoints + streakBonus, 0.0, MAX_PILLAR_SCORE);
        return Math.round(total * 10.0) / 10.0;
    }

    public String getFormattedProgressFraction() {
        return String.format(
                Locale.ROOT,
                "%.1f / %.1f %s",
                currentValue,
                targetValue,
                getUnitLabel()
        );
    }

    public String getDiagnosticHeader() {
        return String.format(
                Locale.ROOT,
                "%s (%s) - %.1f / %.1f pts (%.1f%%) | Streak: %d d (Best: %d d)",
                displayName,
                pillarCode,
                calculateScoreOutOf25(),
                MAX_PILLAR_SCORE,
                getCompletionPercent(),
                streakDays,
                bestStreakDays
        );
    }

    // -------------------------------------------------------------------------
    // Validation & Numeric Helpers
    // -------------------------------------------------------------------------

    protected void validateTarget(double target) throws InvalidDataException {
        if (Double.isNaN(target) || Double.isInfinite(target)
                || target < MIN_TARGET_VALUE || target > MAX_TARGET_VALUE) {
            throw InvalidDataException.outOfRange(
                    displayName + " weekly target",
                    target,
                    MIN_TARGET_VALUE,
                    MAX_TARGET_VALUE,
                    getUnitLabel()
            );
        }
    }

    protected void validateCurrent(double current) throws InvalidDataException {
        if (Double.isNaN(current) || Double.isInfinite(current)
                || current < MIN_CURRENT_VALUE || current > MAX_CURRENT_VALUE) {
            throw InvalidDataException.outOfRange(
                    displayName + " current progress",
                    current,
                    MIN_CURRENT_VALUE,
                    MAX_CURRENT_VALUE,
                    getUnitLabel()
            );
        }
    }

    protected void validateStreak(int streak) throws InvalidDataException {
        if (streak < 0 || streak > MAX_STREAK_DAYS) {
            throw InvalidDataException.outOfRange(
                    displayName + " streak days",
                    streak,
                    0,
                    MAX_STREAK_DAYS,
                    "days"
            );
        }
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    @Override
    public String toString() {
        return "Pillar{" +
                "code='" + pillarCode + '\'' +
                ", name='" + displayName + '\'' +
                ", current=" + currentValue +
                ", target=" + targetValue +
                ", streak=" + streakDays +
                ", score=" + calculateScoreOutOf25() +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Pillar pillar)) return false;
        return Double.compare(pillar.targetValue, targetValue) == 0
                && Double.compare(pillar.currentValue, currentValue) == 0
                && streakDays == pillar.streakDays
                && Objects.equals(pillarCode, pillar.pillarCode)
                && Objects.equals(displayName, pillar.displayName)
                && Objects.equals(motto, pillar.motto);
    }

    @Override
    public int hashCode() {
        return Objects.hash(pillarCode, displayName, motto, targetValue, currentValue, streakDays);
    }
}
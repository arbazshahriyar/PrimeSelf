package model;

import exception.InvalidDataException;
import java.util.Locale;

/**
 * Core contract for any measurable life-discipline domain ("pillar") tracked in
 * {@code PrimeSelf}.
 *
 * <p>Implementations expose domain identity, weekly target and current progress
 * metrics, streak tracking, normalized score calculation, human-readable status
 * and guidance summaries, and text serialization support.</p>
 */
public interface Trackable {

    /**
     * Unique uppercase identifier for this trackable domain (for example:
     * {@code "SALAH"}, {@code "FITNESS"}, {@code "STUDY"}, or {@code "MINDSET"}).
     */
    String getPillarCode();

    /**
     * Short display name shown in tabs, headers, and reports.
     */
    String getDisplayName();

    /**
     * Thematic subtitle or domain focus for this trackable item.
     */
    String getMotto();

    /**
     * Unit label describing the measured quantity (for example: {@code "prayers"},
     * {@code "sessions"}, {@code "hours"}, or {@code "habits"}).
     */
    String getUnitLabel();

    /**
     * Target quantity expected for the current weekly cycle.
     */
    double getTargetValue();

    /**
     * Updates the weekly target value after validating domain constraints.
     */
    void setTargetValue(double targetValue) throws InvalidDataException;

    /**
     * Current accumulated progress value for the active weekly cycle.
     */
    double getCurrentValue();

    /**
     * Sets the current progress value after validating domain constraints.
     */
    void setCurrentValue(double currentValue) throws InvalidDataException;

    /**
     * Adds a positive progress delta to the current weekly total.
     */
    void addProgress(double delta) throws InvalidDataException;

    /**
     * Current consecutive active streak count in days.
     */
    int getStreakDays();

    /**
     * Updates the streak count in days after validating non-negative bounds.
     */
    void setStreakDays(int streakDays) throws InvalidDataException;

    /**
     * Increments the active streak by one day.
     */
    void incrementStreak();

    /**
     * Resets weekly progress while preserving long-term configuration or history
     * according to the implementation's weekly cycle rules.
     */
    void resetWeeklyProgress();

    /**
     * Calculates this pillar's weekly score on a 0.0 to 25.0 scale.
     */
    double calculateScoreOutOf25();

    /**
     * Returns a concise single-line status summary for cards and tables.
     */
    String getStatusSummary();

    /**
     * Returns actionable guidance tailored to the pillar's current state.
     */
    String getGuidance();

    /**
     * Serializes the pillar into a single line suitable for file persistence.
     */
    String toStorageString();

    /**
     * Returns completion ratio clamped between {@code 0.0} and {@code 1.0}.
     */
    default double getCompletionRatio() {
        double target = getTargetValue();
        if (target <= 0.0) {
            return 0.0;
        }
        double ratio = getCurrentValue() / target;
        if (ratio < 0.0) return 0.0;
        if (ratio > 1.0) return 1.0;
        return ratio;
    }

    /**
     * Returns completion percentage rounded to one decimal place (0.0 to 100.0).
     */
    default double getCompletionPercent() {
        return Math.round(getCompletionRatio() * 1000.0) / 10.0;
    }

    /**
     * Returns remaining units needed to hit the weekly target (never negative).
     */
    default double getRemainingToTarget() {
        double remaining = getTargetValue() - getCurrentValue();
        return remaining > 0.0 ? Math.round(remaining * 10.0) / 10.0 : 0.0;
    }

    /**
     * Returns whether the current progress has met or exceeded the weekly target.
     */
    default boolean isTargetMet() {
        return getTargetValue() > 0.0 && getCurrentValue() >= getTargetValue();
    }

    /**
     * Formats a compact diagnostic/summary line for logs and reports.
     */
    default String formatTrackableSummary() {
        return String.format(
                Locale.ROOT,
                "[%s - %s] %.1f / %.1f %s (%.1f%%) | Score: %.1f/25 | Streak: %d d",
                getPillarCode(),
                getDisplayName(),
                getCurrentValue(),
                getTargetValue(),
                getUnitLabel(),
                getCompletionPercent(),
                calculateScoreOutOf25(),
                getStreakDays()
        );
    }
}
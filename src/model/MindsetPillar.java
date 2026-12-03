package model;

import exception.InvalidDataException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Mental clarity, habit discipline, and emotional check-in pillar for {@code PrimeSelf}.
 *
 * <p>Extends {@link Pillar} to track weekly completed habits, current mood/focus
 * rating (1-5), check-in history logs, reflection notes, mood averages, habit
 * streaks, and persistence serialization.</p>
 */
public class MindsetPillar extends Pillar {

    public static final double DEFAULT_WEEKLY_HABITS_TARGET = 14.0;
    public static final int MIN_MOOD_RATING = 1;
    public static final int MAX_MOOD_RATING = 5;
    public static final int DEFAULT_MOOD_RATING = 3;
    public static final int MAX_CHECKINS_STORED = 250;

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ISO_LOCAL_DATE;

    // -------------------------------------------------------------------------
    // Nested Domain Types
    // -------------------------------------------------------------------------

    public enum MoodState {
        LOW(1, "Low / Drained", "Keep expectations gentle; focus on rest, hydration, and one small win."),
        BELOW_AVERAGE(2, "Subdued / Distracted", "Reduce noise and pick a single manageable habit to rebuild momentum."),
        STEADY(3, "Steady / Balanced", "Solid baseline; stay consistent with your daily routines."),
        FOCUSED(4, "Focused / Upbeat", "Strong mental clarity; tackle meaningful habits and deliberate work."),
        PEAK(5, "Locked In / High Clarity", "High energy and focus; channel it cleanly without burning out.");

        private final int rating;
        private final String label;
        private final String guidanceHint;

        MoodState(int rating, String label, String guidanceHint) {
            this.rating = rating;
            this.label = label;
            this.guidanceHint = guidanceHint;
        }

        public int getRating() {
            return rating;
        }

        public String getLabel() {
            return label;
        }

        public String getGuidanceHint() {
            return guidanceHint;
        }

        public static MoodState fromRating(int rating) {
            for (MoodState state : values()) {
                if (state.rating == rating) {
                    return state;
                }
            }
            if (rating < MIN_MOOD_RATING) return LOW;
            if (rating > MAX_MOOD_RATING) return PEAK;
            return STEADY;
        }
    }

    public static final class MindsetCheckInEntry {
        private final String id;
        private final LocalDateTime timestamp;
        private final double habitsCompleted;
        private final int moodRating;
        private final String reflectionNote;

        public MindsetCheckInEntry(double habitsCompleted, int moodRating, String reflectionNote) {
            this(
                    UUID.randomUUID().toString().substring(0, 8),
                    LocalDateTime.now(),
                    habitsCompleted,
                    moodRating,
                    reflectionNote
            );
        }

        public MindsetCheckInEntry(
                String id,
                LocalDateTime timestamp,
                double habitsCompleted,
                int moodRating,
                String reflectionNote
        ) {
            this.id = (id == null || id.isBlank()) ? UUID.randomUUID().toString().substring(0, 8) : id.trim();
            this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
            this.habitsCompleted = Math.max(0.0, round2(habitsCompleted));
            this.moodRating = clampInt(moodRating, MIN_MOOD_RATING, MAX_MOOD_RATING);
            this.reflectionNote = reflectionNote == null ? "" : reflectionNote.trim().replace("|", "/").replace("\n", " ");
        }

        public String getId() {
            return id;
        }

        public LocalDateTime getTimestamp() {
            return timestamp;
        }

        public LocalDate getDate() {
            return timestamp.toLocalDate();
        }

        public double getHabitsCompleted() {
            return habitsCompleted;
        }

        public int getMoodRating() {
            return moodRating;
        }

        public MoodState getMoodState() {
            return MoodState.fromRating(moodRating);
        }

        public String getReflectionNote() {
            return reflectionNote;
        }

        public String toCompactSummary() {
            String notePart = reflectionNote.isEmpty() ? "" : " - " + reflectionNote;
            return String.format(
                    Locale.ROOT,
                    "[%s] %.1f habits | Mood %d/5 (%s)%s",
                    getDate(),
                    habitsCompleted,
                    moodRating,
                    getMoodState().getLabel(),
                    notePart
            );
        }

        public String serialize() {
            return String.join(
                    "~",
                    escapeField(id),
                    timestamp.format(TIMESTAMP_FORMATTER),
                    Double.toString(habitsCompleted),
                    Integer.toString(moodRating),
                    escapeField(reflectionNote)
            );
        }

        public static MindsetCheckInEntry deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 4) {
                return null;
            }
            try {
                String id = unescapeField(p[0]);
                LocalDateTime ts = LocalDateTime.parse(p[1].trim(), TIMESTAMP_FORMATTER);
                double habits = Double.parseDouble(p[2].trim());
                int mood = Integer.parseInt(p[3].trim());
                String note = p.length >= 5 ? unescapeField(p[4]) : "";
                return new MindsetCheckInEntry(id, ts, habits, mood, note);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Core & Extended Mindset State
    // -------------------------------------------------------------------------

    private int moodRating;
    private String latestReflection;
    private int moodSampleCount;
    private int moodRatingSum;

    private final List<MindsetCheckInEntry> checkIns = new ArrayList<>();
    private final Map<LocalDate, Double> dailyHabitsMap = new LinkedHashMap<>();
    private final Map<LocalDate, Integer> dailyMoodMap = new LinkedHashMap<>();

    public MindsetPillar() throws InvalidDataException {
        this(DEFAULT_WEEKLY_HABITS_TARGET, 0.0, 0, DEFAULT_MOOD_RATING);
    }

    public MindsetPillar(
            double weeklyHabitsTarget,
            double completedHabits,
            int streakDays,
            int moodRating
    ) throws InvalidDataException {
        super("MINDSET", "Mindset", "Clarity & Discipline", weeklyHabitsTarget, completedHabits, streakDays);
        validateMood(moodRating);
        this.moodRating = moodRating;
        this.latestReflection = "";
        this.moodSampleCount = 1;
        this.moodRatingSum = moodRating;
    }

    private void validateMood(int rating) throws InvalidDataException {
        if (rating < MIN_MOOD_RATING || rating > MAX_MOOD_RATING) {
            throw InvalidDataException.outOfRange(
                    "Mood / focus rating",
                    rating,
                    MIN_MOOD_RATING,
                    MAX_MOOD_RATING,
                    "rating (1-5)"
            );
        }
    }

    // -------------------------------------------------------------------------
    // Mood & Check-In Logging Methods
    // -------------------------------------------------------------------------

    public int getMoodRating() {
        return moodRating;
    }

    public MoodState getMoodState() {
        return MoodState.fromRating(moodRating);
    }

    public void setMoodRating(int moodRating) throws InvalidDataException {
        validateMood(moodRating);
        this.moodRating = moodRating;
        this.moodSampleCount++;
        this.moodRatingSum += moodRating;
        dailyMoodMap.put(LocalDate.now(), moodRating);
        touchUpdatedAt();
    }

    public String getLatestReflection() {
        return latestReflection;
    }

    public void setLatestReflection(String latestReflection) {
        this.latestReflection = latestReflection == null ? "" : latestReflection.trim().replace("|", "/");
        touchUpdatedAt();
    }

    public void logMindsetCheckIn(double habitsCompleted, int moodRating) throws InvalidDataException {
        logDetailedCheckIn(habitsCompleted, moodRating, "");
    }

    public MindsetCheckInEntry logDetailedCheckIn(
            double habitsCompleted,
            int moodRating,
            String reflectionNote
    ) throws InvalidDataException {
        if (Double.isNaN(habitsCompleted) || Double.isInfinite(habitsCompleted)
                || habitsCompleted < 0.0 || habitsCompleted > 100.0) {
            throw InvalidDataException.outOfRange(
                    "Habits completed",
                    habitsCompleted,
                    0.0,
                    100.0,
                    "habits"
            );
        }
        validateMood(moodRating);

        if (habitsCompleted > 0.0) {
            addProgress(habitsCompleted);
            incrementStreak();
        }

        this.moodRating = moodRating;
        this.moodSampleCount++;
        this.moodRatingSum += moodRating;

        String safeNote = reflectionNote == null ? "" : reflectionNote.trim().replace("|", "/").replace("\n", " ");
        if (!safeNote.isEmpty()) {
            this.latestReflection = safeNote;
        }

        MindsetCheckInEntry entry = new MindsetCheckInEntry(
                UUID.randomUUID().toString().substring(0, 8),
                LocalDateTime.now(),
                round2(habitsCompleted),
                moodRating,
                safeNote
        );

        checkIns.add(entry);
        while (checkIns.size() > MAX_CHECKINS_STORED) {
            checkIns.remove(0);
        }

        LocalDate today = entry.getDate();
        dailyHabitsMap.put(today, round2(dailyHabitsMap.getOrDefault(today, 0.0) + entry.getHabitsCompleted()));
        dailyMoodMap.put(today, moodRating);

        return entry;
    }

    public MindsetCheckInEntry undoLastCheckIn() {
        if (checkIns.isEmpty()) {
            return null;
        }
        MindsetCheckInEntry removed = checkIns.remove(checkIns.size() - 1);
        if (moodSampleCount > 1) {
            moodSampleCount--;
            moodRatingSum = Math.max(MIN_MOOD_RATING, moodRatingSum - removed.getMoodRating());
        }
        if (!checkIns.isEmpty()) {
            this.moodRating = checkIns.get(checkIns.size() - 1).getMoodRating();
        } else {
            this.moodRating = DEFAULT_MOOD_RATING;
        }

        LocalDate d = removed.getDate();
        double updatedDayHabits = round2(
                Math.max(0.0, dailyHabitsMap.getOrDefault(d, 0.0) - removed.getHabitsCompleted())
        );
        if (updatedDayHabits == 0.0) {
            dailyHabitsMap.remove(d);
        } else {
            dailyHabitsMap.put(d, updatedDayHabits);
        }

        try {
            if (removed.getHabitsCompleted() > 0.0) {
                setCurrentValue(Math.max(0.0, getCurrentValue() - removed.getHabitsCompleted()));
            }
        } catch (InvalidDataException ignored) {
            // Safe fallback
        }
        return removed;
    }

    @Override
    public void resetWeeklyProgress() {
        super.resetWeeklyProgress();
        this.moodSampleCount = 1;
        this.moodRatingSum = this.moodRating;
        dailyHabitsMap.clear();
        dailyMoodMap.clear();
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Scoring, Analytics, Status & Guidance
    // -------------------------------------------------------------------------

    @Override
    public double calculateScoreOutOf25() {
        double habitRatio = getCompletionRatio();
        double habitScore = habitRatio * 18.0;
        double moodScore = ((clampInt(moodRating, MIN_MOOD_RATING, MAX_MOOD_RATING) - 1.0) / 4.0) * 5.0;
        double streakBonus = Math.min(2.0, getStreakDays() * 0.25);
        double total = clamp(habitScore + moodScore + streakBonus, 0.0, MAX_PILLAR_SCORE);
        return Math.round(total * 10.0) / 10.0;
    }

    public double getAverageMoodRating() {
        if (moodSampleCount <= 0) {
            return moodRating;
        }
        return Math.round(((double) moodRatingSum / moodSampleCount) * 10.0) / 10.0;
    }

    public double getTodayHabitsCompleted() {
        return dailyHabitsMap.getOrDefault(LocalDate.now(), 0.0);
    }

    public Map<DayOfWeek, Double> getHabitsByDayOfWeek() {
        Map<DayOfWeek, Double> map = new LinkedHashMap<>();
        for (DayOfWeek dow : DayOfWeek.values()) {
            map.put(dow, 0.0);
        }
        for (MindsetCheckInEntry entry : checkIns) {
            DayOfWeek dow = entry.getDate().getDayOfWeek();
            map.put(dow, round2(map.get(dow) + entry.getHabitsCompleted()));
        }
        return map;
    }

    @Override
    public String getUnitLabel() {
        return "habits";
    }

    @Override
    public String getStatusSummary() {
        return String.format(
                Locale.ROOT,
                "%.1f / %.1f habits | Mood: %d/5 | Streak: %d d",
                getCurrentValue(),
                getTargetValue(),
                moodRating,
                getStreakDays()
        );
    }

    @Override
    public String getGuidance() {
        MoodState state = getMoodState();
        double remaining = getRemainingToTarget();
        String progressPart = remaining == 0.0
                ? "Weekly habit target achieved."
                : String.format(Locale.ROOT, "%.1f habit(s) remaining for your weekly target.", remaining);
        return progressPart + " Mood is " + moodRating + "/5 (" + state.getLabel() + ") — " + state.getGuidanceHint();
    }

    public String formatDetailedReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== MINDSET PILLAR DETAILED REPORT ===\n");
        sb.append(String.format(
                Locale.ROOT,
                "Weekly Progress: %.1f / %.1f habits (%.1f%%) | Score: %.1f / 25.0 | Streak: %d d (Best: %d d)%n",
                getCurrentValue(),
                getTargetValue(),
                getCompletionPercent(),
                calculateScoreOutOf25(),
                getStreakDays(),
                getBestStreakDays()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Current Mood: %d/5 (%s) | Session Avg Mood: %.1f/5 | Check-Ins: %d%n",
                moodRating,
                getMoodState().getLabel(),
                getAverageMoodRating(),
                checkIns.size()
        ));
        if (!latestReflection.isBlank()) {
            sb.append("Latest Reflection: ").append(latestReflection).append("\n");
        }
        if (!checkIns.isEmpty()) {
            sb.append("\nRecent Check-Ins:\n");
            int start = Math.max(0, checkIns.size() - 6);
            for (int i = checkIns.size() - 1; i >= start; i--) {
                sb.append("  - ").append(checkIns.get(i).toCompactSummary()).append("\n");
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Storage Serialization (Backward-Compatible Core + Extended State)
    // -------------------------------------------------------------------------

    @Override
    public String toStorageString() {
        return String.format(
                Locale.ROOT,
                "MINDSET|%.2f|%.2f|%d|%d",
                getTargetValue(),
                getCurrentValue(),
                getStreakDays(),
                moodRating
        );
    }

    public String toExtendedStorageString() {
        String checkInPayload = checkIns.stream()
                .map(MindsetCheckInEntry::serialize)
                .collect(Collectors.joining(";"));

        return String.join(
                "|",
                "MINDSET_EXT",
                format2(getTargetValue()),
                format2(getCurrentValue()),
                Integer.toString(getStreakDays()),
                Integer.toString(moodRating),
                Integer.toString(moodSampleCount),
                Integer.toString(moodRatingSum),
                escapePipe(latestReflection),
                escapePipe(checkInPayload)
        );
    }

    public static MindsetPillar fromStorageString(String[] parts) throws InvalidDataException {
        if (parts == null || parts.length < 4) {
            throw InvalidDataException.corruptedStorage(
                    "MindsetPillar",
                    "Invalid MINDSET storage record; expected at least 4 fields.",
                    null
            );
        }
        try {
            double target = Double.parseDouble(parts[1].trim());
            double current = Double.parseDouble(parts[2].trim());
            int streak = Integer.parseInt(parts[3].trim());
            int mood = parts.length >= 5 ? Integer.parseInt(parts[4].trim()) : DEFAULT_MOOD_RATING;
            return new MindsetPillar(target, current, streak, mood);
        } catch (NumberFormatException ex) {
            throw InvalidDataException.corruptedStorage(
                    "MindsetPillar",
                    "Failed to parse numeric fields in MINDSET storage record.",
                    ex
            );
        }
    }

    public static MindsetPillar fromExtendedStorageString(String serialized) throws InvalidDataException {
        if (serialized == null || serialized.isBlank()) {
            throw InvalidDataException.corruptedStorage("MindsetPillar", "Empty MINDSET extended record.", null);
        }
        String[] parts = serialized.split("\\|", -1);
        int offset = "MINDSET_EXT".equalsIgnoreCase(parts[0].trim()) ? 1 : 0;
        if (parts.length < offset + 3) {
            throw InvalidDataException.corruptedStorage("MindsetPillar", "Missing core MINDSET fields.", null);
        }

        try {
            double target = Double.parseDouble(parts[offset].trim());
            double current = Double.parseDouble(parts[offset + 1].trim());
            int streak = Integer.parseInt(parts[offset + 2].trim());
            int mood = parts.length > offset + 3
                    ? clampInt(Integer.parseInt(parts[offset + 3].trim()), MIN_MOOD_RATING, MAX_MOOD_RATING)
                    : DEFAULT_MOOD_RATING;

            MindsetPillar pillar = new MindsetPillar(target, current, streak, mood);
            if (parts.length > offset + 4) {
                pillar.moodSampleCount = Math.max(1, Integer.parseInt(parts[offset + 4].trim()));
            }
            if (parts.length > offset + 5) {
                pillar.moodRatingSum = Math.max(mood, Integer.parseInt(parts[offset + 5].trim()));
            }
            if (parts.length > offset + 6) {
                pillar.latestReflection = unescapePipe(parts[offset + 6]);
            }
            if (parts.length > offset + 7 && !parts[offset + 7].isBlank()) {
                for (String token : unescapePipe(parts[offset + 7]).split(";")) {
                    MindsetCheckInEntry entry = MindsetCheckInEntry.deserialize(token);
                    if (entry != null) {
                        pillar.checkIns.add(entry);
                        LocalDate d = entry.getDate();
                        pillar.dailyHabitsMap.put(
                                d,
                                round2(pillar.dailyHabitsMap.getOrDefault(d, 0.0) + entry.getHabitsCompleted())
                        );
                        pillar.dailyMoodMap.put(d, entry.getMoodRating());
                    }
                }
            }
            return pillar;
        } catch (InvalidDataException ex) {
            throw ex;
        } catch (Exception ex) {
            throw InvalidDataException.corruptedStorage("MindsetPillar", "Corrupted MINDSET extended record.", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Collection Accessors & Helpers
    // -------------------------------------------------------------------------

    public List<MindsetCheckInEntry> getCheckIns() {
        return Collections.unmodifiableList(checkIns);
    }

    public Map<LocalDate, Double> getDailyHabitsMap() {
        Map<LocalDate, Double> sorted = new LinkedHashMap<>();
        dailyHabitsMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    public Map<LocalDate, Integer> getDailyMoodMap() {
        Map<LocalDate, Integer> sorted = new LinkedHashMap<>();
        dailyMoodMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private static int clampInt(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static String format2(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String escapeField(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("~", "/")
                .replace("|", "/")
                .replace(";", ",")
                .replace("\n", " ")
                .replace("\r", " ");
    }

    private static String unescapeField(String s) {
        if (s == null) return "";
        return s.replace("\\\\", "\\");
    }

    private static String escapePipe(String s) {
        if (s == null) return "";
        return s.replace("|", "%7C");
    }

    private static String unescapePipe(String s) {
        if (s == null) return "";
        return s.replace("%7C", "|");
    }

    @Override
    public String toString() {
        return "MindsetPillar{" +
                "current=" + getCurrentValue() +
                ", target=" + getTargetValue() +
                ", streak=" + getStreakDays() +
                ", moodRating=" + moodRating +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MindsetPillar that)) return false;
        if (!super.equals(o)) return false;
        return moodRating == that.moodRating
                && Objects.equals(latestReflection, that.latestReflection);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), moodRating, latestReflection);
    }
}
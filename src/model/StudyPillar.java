package model;

import exception.InvalidDataException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Academic and deep-focus discipline pillar for {@code PrimeSelf}.
 *
 * <p>Extends {@link Pillar} to track weekly study hours, active focus topic,
 * individual study sessions, focus depth/quality levels, Pomodoro/block counts,
 * topic hour totals, daily study targets, and persistence serialization.</p>
 */
public class StudyPillar extends Pillar {

    public static final double DEFAULT_WEEKLY_HOURS_TARGET = 15.0;
    public static final double DEFAULT_DAILY_HOURS_TARGET = 2.5;
    public static final String DEFAULT_FOCUS_TOPIC = "Core Concepts";
    public static final int MAX_SESSIONS_STORED = 250;

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ISO_LOCAL_DATE;

    // -------------------------------------------------------------------------
    // Nested Domain Types
    // -------------------------------------------------------------------------

    public enum FocusQuality {
        SHALLOW("Shallow / Review", 0.85, "Light reading, note整理, or routine review"),
        STEADY("Steady Focus", 1.00, "Consistent problem solving or coursework"),
        DEEP_WORK("Deep Work", 1.15, "Uninterrupted high-concentration blocks"),
        FLOW_STATE("Peak Deep Focus", 1.25, "Sustained high-output mastery session");

        private final String label;
        private final double qualityMultiplier;
        private final String description;

        FocusQuality(String label, double qualityMultiplier, String description) {
            this.label = label;
            this.qualityMultiplier = qualityMultiplier;
            this.description = description;
        }

        public String getLabel() {
            return label;
        }

        public double getQualityMultiplier() {
            return qualityMultiplier;
        }

        public String getDescription() {
            return description;
        }

        public static FocusQuality fromString(String raw) {
            if (raw == null || raw.isBlank()) {
                return STEADY;
            }
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            for (FocusQuality fq : values()) {
                if (fq.name().equals(norm) || fq.label.equalsIgnoreCase(raw.trim())) {
                    return fq;
                }
            }
            if (norm.contains("SHALLOW") || norm.contains("LIGHT") || norm.contains("REVIEW")) {
                return SHALLOW;
            }
            if (norm.contains("FLOW") || norm.contains("PEAK")) {
                return FLOW_STATE;
            }
            if (norm.contains("DEEP")) {
                return DEEP_WORK;
            }
            return STEADY;
        }
    }

    public static final class StudySessionEntry {
        private final String id;
        private final LocalDateTime timestamp;
        private final String topic;
        private final double hours;
        private final FocusQuality quality;
        private final int focusBlocks;
        private final String notes;

        public StudySessionEntry(
                String topic,
                double hours,
                FocusQuality quality,
                int focusBlocks,
                String notes
        ) {
            this(
                    UUID.randomUUID().toString().substring(0, 8),
                    LocalDateTime.now(),
                    topic,
                    hours,
                    quality,
                    focusBlocks,
                    notes
            );
        }

        public StudySessionEntry(
                String id,
                LocalDateTime timestamp,
                String topic,
                double hours,
                FocusQuality quality,
                int focusBlocks,
                String notes
        ) {
            this.id = (id == null || id.isBlank()) ? UUID.randomUUID().toString().substring(0, 8) : id.trim();
            this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
            this.topic = sanitizeTopic(topic);
            this.hours = Math.max(0.05, round2(hours));
            this.quality = quality != null ? quality : FocusQuality.STEADY;
            this.focusBlocks = Math.max(1, focusBlocks);
            this.notes = notes == null ? "" : notes.trim().replace("|", "/").replace("\n", " ");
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

        public String getTopic() {
            return topic;
        }

        public double getHours() {
            return hours;
        }

        public FocusQuality getQuality() {
            return quality;
        }

        public int getFocusBlocks() {
            return focusBlocks;
        }

        public String getNotes() {
            return notes;
        }

        public double getEffectiveHours() {
            return round2(hours * quality.getQualityMultiplier());
        }

        public String toCompactSummary() {
            String notePart = notes.isEmpty() ? "" : " - " + notes;
            return String.format(
                    Locale.ROOT,
                    "[%s] %s (%.1f hrs, %s, %d blocks)%s",
                    getDate(),
                    topic,
                    hours,
                    quality.getLabel(),
                    focusBlocks,
                    notePart
            );
        }

        public String serialize() {
            return String.join(
                    "~",
                    escapeField(id),
                    timestamp.format(TIMESTAMP_FORMATTER),
                    escapeField(topic),
                    Double.toString(hours),
                    quality.name(),
                    Integer.toString(focusBlocks),
                    escapeField(notes)
            );
        }

        public static StudySessionEntry deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 6) {
                return null;
            }
            try {
                String id = unescapeField(p[0]);
                LocalDateTime ts = LocalDateTime.parse(p[1].trim(), TIMESTAMP_FORMATTER);
                String topic = unescapeField(p[2]);
                double hrs = Double.parseDouble(p[3].trim());
                FocusQuality fq = FocusQuality.fromString(p[4]);
                int blocks = Integer.parseInt(p[5].trim());
                String notes = p.length >= 7 ? unescapeField(p[6]) : "";
                return new StudySessionEntry(id, ts, topic, hrs, fq, blocks, notes);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Core & Extended Study State
    // -------------------------------------------------------------------------

    private String focusTopic;
    private double dailyHoursTarget;
    private int totalFocusBlocks;
    private String studyPlanNote;

    private final List<StudySessionEntry> sessions = new ArrayList<>();
    private final Map<String, Double> topicHoursMap = new LinkedHashMap<>();
    private final Map<LocalDate, Double> dailyHoursMap = new LinkedHashMap<>();
    private final EnumMap<FocusQuality, Double> qualityHoursMap = new EnumMap<>(FocusQuality.class);

    public StudyPillar() throws InvalidDataException {
        this(DEFAULT_WEEKLY_HOURS_TARGET, 0.0, 0, DEFAULT_FOCUS_TOPIC);
    }

    public StudyPillar(
            double weeklyHoursTarget,
            double completedHours,
            int streakDays,
            String focusTopic
    ) throws InvalidDataException {
        super("STUDY", "Study", "Knowledge & Mastery", weeklyHoursTarget, completedHours, streakDays);
        this.focusTopic = sanitizeTopic(focusTopic);
        this.dailyHoursTarget = DEFAULT_DAILY_HOURS_TARGET;
        this.totalFocusBlocks = 0;
        this.studyPlanNote = "";
        initializeQualityMap();
    }

    private void initializeQualityMap() {
        for (FocusQuality fq : FocusQuality.values()) {
            qualityHoursMap.put(fq, 0.0);
        }
    }

    // -------------------------------------------------------------------------
    // Topic & Study Session Logging
    // -------------------------------------------------------------------------

    public String getFocusTopic() {
        return focusTopic;
    }

    public void setFocusTopic(String focusTopic) {
        this.focusTopic = sanitizeTopic(focusTopic);
        touchUpdatedAt();
    }

    public double getDailyHoursTarget() {
        return dailyHoursTarget;
    }

    public void setDailyHoursTarget(double dailyHoursTarget) throws InvalidDataException {
        if (Double.isNaN(dailyHoursTarget) || Double.isInfinite(dailyHoursTarget)
                || dailyHoursTarget < 0.25 || dailyHoursTarget > 24.0) {
            throw InvalidDataException.outOfRange(
                    "Daily study target",
                    dailyHoursTarget,
                    0.25,
                    24.0,
                    "hours"
            );
        }
        this.dailyHoursTarget = round2(dailyHoursTarget);
        touchUpdatedAt();
    }

    public int getTotalFocusBlocks() {
        return totalFocusBlocks;
    }

    public String getStudyPlanNote() {
        return studyPlanNote;
    }

    public void setStudyPlanNote(String studyPlanNote) {
        this.studyPlanNote = studyPlanNote == null ? "" : studyPlanNote.trim().replace("|", "/");
        touchUpdatedAt();
    }

    public void logStudySession(double hours, String topic) throws InvalidDataException {
        logDetailedStudySession(hours, topic, FocusQuality.STEADY, 1, "");
    }

    public StudySessionEntry logDetailedStudySession(
            double hours,
            String topic,
            FocusQuality quality,
            int focusBlocks,
            String notes
    ) throws InvalidDataException {
        if (Double.isNaN(hours) || Double.isInfinite(hours) || hours <= 0.0 || hours > 24.0) {
            throw InvalidDataException.outOfRange("Study hours", hours, 0.05, 24.0, "hours");
        }
        int safeBlocks = Math.max(1, focusBlocks);
        FocusQuality safeQuality = quality != null ? quality : FocusQuality.STEADY;
        String safeTopic = sanitizeTopic(topic != null && !topic.isBlank() ? topic : this.focusTopic);

        this.focusTopic = safeTopic;
        addProgress(hours);
        incrementStreak();

        this.totalFocusBlocks += safeBlocks;
        StudySessionEntry entry = new StudySessionEntry(
                UUID.randomUUID().toString().substring(0, 8),
                LocalDateTime.now(),
                safeTopic,
                round2(hours),
                safeQuality,
                safeBlocks,
                notes
        );

        sessions.add(entry);
        while (sessions.size() > MAX_SESSIONS_STORED) {
            sessions.remove(0);
        }

        String topicKey = safeTopic.toLowerCase(Locale.ROOT);
        topicHoursMap.put(topicKey, round2(topicHoursMap.getOrDefault(topicKey, 0.0) + entry.getHours()));

        LocalDate today = entry.getDate();
        dailyHoursMap.put(today, round2(dailyHoursMap.getOrDefault(today, 0.0) + entry.getHours()));

        qualityHoursMap.put(
                safeQuality,
                round2(qualityHoursMap.getOrDefault(safeQuality, 0.0) + entry.getHours())
        );

        return entry;
    }

    public StudySessionEntry undoLastStudySession() {
        if (sessions.isEmpty()) {
            return null;
        }
        StudySessionEntry removed = sessions.remove(sessions.size() - 1);
        this.totalFocusBlocks = Math.max(0, this.totalFocusBlocks - removed.getFocusBlocks());

        String topicKey = removed.getTopic().toLowerCase(Locale.ROOT);
        double nextTopicHrs = round2(Math.max(0.0, topicHoursMap.getOrDefault(topicKey, 0.0) - removed.getHours()));
        if (nextTopicHrs == 0.0) {
            topicHoursMap.remove(topicKey);
        } else {
            topicHoursMap.put(topicKey, nextTopicHrs);
        }

        LocalDate d = removed.getDate();
        double nextDayHrs = round2(Math.max(0.0, dailyHoursMap.getOrDefault(d, 0.0) - removed.getHours()));
        if (nextDayHrs == 0.0) {
            dailyHoursMap.remove(d);
        } else {
            dailyHoursMap.put(d, nextDayHrs);
        }

        qualityHoursMap.put(
                removed.getQuality(),
                round2(Math.max(0.0, qualityHoursMap.getOrDefault(removed.getQuality(), 0.0) - removed.getHours()))
        );

        try {
            setCurrentValue(Math.max(0.0, getCurrentValue() - removed.getHours()));
        } catch (InvalidDataException ignored) {
            // Safe fallback
        }
        return removed;
    }

    @Override
    public void resetWeeklyProgress() {
        super.resetWeeklyProgress();
        this.totalFocusBlocks = 0;
        dailyHoursMap.clear();
        initializeQualityMap();
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Scoring, Analytics, Status & Guidance
    // -------------------------------------------------------------------------

    @Override
    public double calculateScoreOutOf25() {
        double ratio = getCompletionRatio();
        double baseScore = ratio * 21.5;
        double streakBonus = Math.min(2.0, getStreakDays() * 0.25);
        double deepWorkBonus = 0.0;

        double logged = getTotalSessionHours();
        if (logged > 0.0) {
            double deepHrs = qualityHoursMap.getOrDefault(FocusQuality.DEEP_WORK, 0.0)
                    + qualityHoursMap.getOrDefault(FocusQuality.FLOW_STATE, 0.0);
            double deepRatio = Math.min(1.0, deepHrs / logged);
            deepWorkBonus = deepRatio * 1.5;
        }

        double score = clamp(baseScore + streakBonus + deepWorkBonus, 0.0, MAX_PILLAR_SCORE);
        return Math.round(score * 10.0) / 10.0;
    }

    public double getTotalSessionHours() {
        if (!sessions.isEmpty()) {
            double sum = 0.0;
            for (StudySessionEntry s : sessions) {
                sum += s.getHours();
            }
            return round2(sum);
        }
        return getCurrentValue();
    }

    public double getEffectiveStudyHours() {
        double sum = 0.0;
        for (StudySessionEntry s : sessions) {
            sum += s.getEffectiveHours();
        }
        return sum > 0.0 ? round2(sum) : getCurrentValue();
    }

    public double getTodayStudyHours() {
        return dailyHoursMap.getOrDefault(LocalDate.now(), 0.0);
    }

    public String getTopStudiedTopic() {
        String top = null;
        double maxHrs = -1.0;
        for (Map.Entry<String, Double> entry : topicHoursMap.entrySet()) {
            if (entry.getValue() > maxHrs) {
                maxHrs = entry.getValue();
                top = entry.getKey();
            }
        }
        if (top == null) {
            return focusTopic;
        }
        return Character.toUpperCase(top.charAt(0)) + top.substring(1);
    }

    public Map<DayOfWeek, Double> getHoursByDayOfWeek() {
        Map<DayOfWeek, Double> map = new LinkedHashMap<>();
        for (DayOfWeek dow : DayOfWeek.values()) {
            map.put(dow, 0.0);
        }
        for (StudySessionEntry s : sessions) {
            DayOfWeek dow = s.getDate().getDayOfWeek();
            map.put(dow, round2(map.get(dow) + s.getHours()));
        }
        return map;
    }

    @Override
    public String getUnitLabel() {
        return "hours";
    }

    @Override
    public String getStatusSummary() {
        return String.format(
                Locale.ROOT,
                "%.1f / %.1f hrs | Focus: %s | Streak: %d d",
                getCurrentValue(),
                getTargetValue(),
                focusTopic,
                getStreakDays()
        );
    }

    @Override
    public String getGuidance() {
        double remaining = getRemainingToTarget();
        double todayHrs = getTodayStudyHours();
        if (remaining == 0.0) {
            return "Weekly study target reached on " + focusTopic + ". Consolidate what you learned with active recall, "
                    + "practice problems, or brief summary notes while protecting your " + getStreakDays() + "-day streak.";
        }
        if (todayHrs < dailyHoursTarget) {
            double leftToday = round2(dailyHoursTarget - todayHrs);
            return String.format(
                    Locale.ROOT,
                    "%.1f hr(s) left for your weekly target and %.1f hr(s) left toward today's %.1f-hr goal on %s. "
                            + "Use distraction-free focus blocks to build momentum.",
                    remaining,
                    leftToday,
                    dailyHoursTarget,
                    focusTopic
            );
        }
        return String.format(
                Locale.ROOT,
                "Daily study goal met (%.1f hrs today) with %.1f hr(s) remaining this week on %s. "
                        + "Keep pacing steady sessions so you finish comfortably ahead.",
                todayHrs,
                remaining,
                focusTopic
        );
    }

    public String formatDetailedReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== STUDY PILLAR DETAILED REPORT ===\n");
        sb.append(String.format(
                Locale.ROOT,
                "Weekly Progress: %.1f / %.1f hrs (%.1f%%) | Score: %.1f / 25.0 | Streak: %d d (Best: %d d)%n",
                getCurrentValue(),
                getTargetValue(),
                getCompletionPercent(),
                calculateScoreOutOf25(),
                getStreakDays(),
                getBestStreakDays()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Active Topic: %s | Today: %.1f / %.1f hrs | Focus Blocks: %d | Effective Hrs: %.1f%n",
                focusTopic,
                getTodayStudyHours(),
                dailyHoursTarget,
                totalFocusBlocks,
                getEffectiveStudyHours()
        ));
        if (!studyPlanNote.isBlank()) {
            sb.append("Plan Note: ").append(studyPlanNote).append("\n");
        }
        if (!topicHoursMap.isEmpty()) {
            sb.append("\nHours by Topic:\n");
            for (Map.Entry<String, Double> entry : topicHoursMap.entrySet()) {
                sb.append(String.format(Locale.ROOT, "  - %s: %.1f hrs%n", entry.getKey(), entry.getValue()));
            }
        }
        if (!sessions.isEmpty()) {
            sb.append("\nRecent Study Sessions:\n");
            int start = Math.max(0, sessions.size() - 6);
            for (int i = sessions.size() - 1; i >= start; i--) {
                sb.append("  - ").append(sessions.get(i).toCompactSummary()).append("\n");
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
                "STUDY|%.2f|%.2f|%d|%s",
                getTargetValue(),
                getCurrentValue(),
                getStreakDays(),
                escapePipe(focusTopic)
        );
    }

    public String toExtendedStorageString() {
        String sessionPayload = sessions.stream()
                .map(StudySessionEntry::serialize)
                .collect(Collectors.joining(";"));

        return String.join(
                "|",
                "STUDY_EXT",
                format2(getTargetValue()),
                format2(getCurrentValue()),
                Integer.toString(getStreakDays()),
                escapePipe(focusTopic),
                format2(dailyHoursTarget),
                Integer.toString(totalFocusBlocks),
                escapePipe(studyPlanNote),
                escapePipe(sessionPayload)
        );
    }

    public static StudyPillar fromStorageString(String[] parts) throws InvalidDataException {
        if (parts == null || parts.length < 4) {
            throw InvalidDataException.corruptedStorage(
                    "StudyPillar",
                    "Invalid STUDY storage record; expected at least 4 fields.",
                    null
            );
        }
        try {
            double target = Double.parseDouble(parts[1].trim());
            double current = Double.parseDouble(parts[2].trim());
            int streak = Integer.parseInt(parts[3].trim());
            String topic = parts.length >= 5 ? unescapePipe(parts[4].trim()) : DEFAULT_FOCUS_TOPIC;
            return new StudyPillar(target, current, streak, topic);
        } catch (NumberFormatException ex) {
            throw InvalidDataException.corruptedStorage(
                    "StudyPillar",
                    "Failed to parse numeric fields in STUDY storage record.",
                    ex
            );
        }
    }

    public static StudyPillar fromExtendedStorageString(String serialized) throws InvalidDataException {
        if (serialized == null || serialized.isBlank()) {
            throw InvalidDataException.corruptedStorage("StudyPillar", "Empty STUDY extended record.", null);
        }
        String[] parts = serialized.split("\\|", -1);
        int offset = "STUDY_EXT".equalsIgnoreCase(parts[0].trim()) ? 1 : 0;
        if (parts.length < offset + 3) {
            throw InvalidDataException.corruptedStorage("StudyPillar", "Missing core STUDY fields.", null);
        }

        try {
            double target = Double.parseDouble(parts[offset].trim());
            double current = Double.parseDouble(parts[offset + 1].trim());
            int streak = Integer.parseInt(parts[offset + 2].trim());
            String topic = parts.length > offset + 3 ? unescapePipe(parts[offset + 3].trim()) : DEFAULT_FOCUS_TOPIC;

            StudyPillar pillar = new StudyPillar(target, current, streak, topic);
            if (parts.length > offset + 4) {
                pillar.dailyHoursTarget = clamp(
                        round2(Double.parseDouble(parts[offset + 4].trim())),
                        0.25,
                        24.0
                );
            }
            if (parts.length > offset + 5) {
                pillar.totalFocusBlocks = Math.max(0, Integer.parseInt(parts[offset + 5].trim()));
            }
            if (parts.length > offset + 6) {
                pillar.studyPlanNote = unescapePipe(parts[offset + 6]);
            }
            if (parts.length > offset + 7 && !parts[offset + 7].isBlank()) {
                for (String token : unescapePipe(parts[offset + 7]).split(";")) {
                    StudySessionEntry entry = StudySessionEntry.deserialize(token);
                    if (entry != null) {
                        pillar.sessions.add(entry);
                        String key = entry.getTopic().toLowerCase(Locale.ROOT);
                        pillar.topicHoursMap.put(
                                key,
                                round2(pillar.topicHoursMap.getOrDefault(key, 0.0) + entry.getHours())
                        );
                        pillar.dailyHoursMap.put(
                                entry.getDate(),
                                round2(pillar.dailyHoursMap.getOrDefault(entry.getDate(), 0.0) + entry.getHours())
                        );
                        pillar.qualityHoursMap.put(
                                entry.getQuality(),
                                round2(pillar.qualityHoursMap.getOrDefault(entry.getQuality(), 0.0) + entry.getHours())
                        );
                    }
                }
            }
            return pillar;
        } catch (InvalidDataException ex) {
            throw ex;
        } catch (Exception ex) {
            throw InvalidDataException.corruptedStorage("StudyPillar", "Corrupted STUDY extended record.", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Collection Accessors & Helpers
    // -------------------------------------------------------------------------

    public List<StudySessionEntry> getSessions() {
        return Collections.unmodifiableList(sessions);
    }

    public Map<String, Double> getTopicHoursMap() {
        return Collections.unmodifiableMap(topicHoursMap);
    }

    public Map<LocalDate, Double> getDailyHoursMap() {
        Map<LocalDate, Double> sorted = new LinkedHashMap<>();
        dailyHoursMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private static String sanitizeTopic(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_FOCUS_TOPIC;
        }
        String cleaned = raw.trim().replace("|", "/").replace("~", "-").replace(";", ",");
        return cleaned.isEmpty() ? DEFAULT_FOCUS_TOPIC : cleaned;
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
        return "StudyPillar{" +
                "current=" + getCurrentValue() +
                ", target=" + getTargetValue() +
                ", streak=" + getStreakDays() +
                ", focusTopic='" + focusTopic + '\'' +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StudyPillar that)) return false;
        if (!super.equals(o)) return false;
        return totalFocusBlocks == that.totalFocusBlocks
                && Double.compare(that.dailyHoursTarget, dailyHoursTarget) == 0
                && Objects.equals(focusTopic, that.focusTopic);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), focusTopic, dailyHoursTarget, totalFocusBlocks);
    }
}
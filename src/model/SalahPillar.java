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
 * Spiritual discipline pillar tracking the five daily prayers (Fajr, Dhuhr, Asr,
 * Maghrib, Isha), daily checklists, quick-logged prayers, prayer history entries,
 * Jumu'ah and congregation/on-time habits, and weekly prayer targets in {@code PrimeSelf}.
 */
public class SalahPillar extends Pillar {

    public static final int PRAYERS_PER_DAY = 5;
    public static final int DAYS_PER_WEEK = 7;
    public static final int DEFAULT_WEEKLY_PRAYER_TARGET = 35;
    public static final int MAX_WEEKLY_PRAYER_TARGET = 140;
    public static final int MAX_HISTORY_ENTRIES = 300;

    private static final String[] PRAYER_NAMES = {
            "Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"
    };

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ISO_LOCAL_DATE;

    // -------------------------------------------------------------------------
    // Nested Domain Types
    // -------------------------------------------------------------------------

    public enum PrayerSlot {
        FAJR(0, "Fajr", "Dawn prayer"),
        DHUHR(1, "Dhuhr", "Midday prayer"),
        ASR(2, "Asr", "Afternoon prayer"),
        MAGHRIB(3, "Maghrib", "Sunset prayer"),
        ISHA(4, "Isha", "Night prayer");

        private final int index;
        private final String displayName;
        private final String timeWindowHint;

        PrayerSlot(int index, String displayName, String timeWindowHint) {
            this.index = index;
            this.displayName = displayName;
            this.timeWindowHint = timeWindowHint;
        }

        public int getIndex() {
            return index;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getTimeWindowHint() {
            return timeWindowHint;
        }

        public static PrayerSlot fromIndex(int index) {
            for (PrayerSlot slot : values()) {
                if (slot.index == index) {
                    return slot;
                }
            }
            return FAJR;
        }

        public static PrayerSlot fromName(String raw) {
            if (raw == null || raw.isBlank()) {
                return FAJR;
            }
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            for (PrayerSlot slot : values()) {
                if (slot.name().equals(norm) || slot.displayName.equalsIgnoreCase(raw.trim())) {
                    return slot;
                }
            }
            return FAJR;
        }
    }

    public static final class PrayerLogEntry {
        private final String id;
        private final LocalDateTime loggedAt;
        private final PrayerSlot slot;
        private final boolean inCongregation;
        private final boolean onTime;
        private final String note;

        public PrayerLogEntry(PrayerSlot slot, boolean inCongregation, boolean onTime, String note) {
            this(
                    UUID.randomUUID().toString().substring(0, 8),
                    LocalDateTime.now(),
                    slot,
                    inCongregation,
                    onTime,
                    note
            );
        }

        public PrayerLogEntry(
                String id,
                LocalDateTime loggedAt,
                PrayerSlot slot,
                boolean inCongregation,
                boolean onTime,
                String note
        ) {
            this.id = (id == null || id.isBlank()) ? UUID.randomUUID().toString().substring(0, 8) : id.trim();
            this.loggedAt = loggedAt != null ? loggedAt : LocalDateTime.now();
            this.slot = slot != null ? slot : PrayerSlot.FAJR;
            this.inCongregation = inCongregation;
            this.onTime = onTime;
            this.note = note == null ? "" : note.trim().replace("|", "/").replace("\n", " ");
        }

        public String getId() {
            return id;
        }

        public LocalDateTime getLoggedAt() {
            return loggedAt;
        }

        public LocalDate getDate() {
            return loggedAt.toLocalDate();
        }

        public PrayerSlot getSlot() {
            return slot;
        }

        public boolean isInCongregation() {
            return inCongregation;
        }

        public boolean isOnTime() {
            return onTime;
        }

        public String getNote() {
            return note;
        }

        public String toCompactSummary() {
            List<String> tags = new ArrayList<>();
            if (inCongregation) tags.add("Jama'ah");
            if (onTime) tags.add("On Time");
            String tagStr = tags.isEmpty() ? "" : " [" + String.join(", ", tags) + "]";
            String noteStr = note.isEmpty() ? "" : " - " + note;
            return String.format(
                    Locale.ROOT,
                    "[%s] %s%s%s",
                    getDate(),
                    slot.getDisplayName(),
                    tagStr,
                    noteStr
            );
        }

        public String serialize() {
            return String.join(
                    "~",
                    escapeField(id),
                    loggedAt.format(TIMESTAMP_FORMATTER),
                    slot.name(),
                    Boolean.toString(inCongregation),
                    Boolean.toString(onTime),
                    escapeField(note)
            );
        }

        public static PrayerLogEntry deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 5) {
                return null;
            }
            try {
                String id = unescapeField(p[0]);
                LocalDateTime ts = LocalDateTime.parse(p[1].trim(), TIMESTAMP_FORMATTER);
                PrayerSlot slot = PrayerSlot.fromName(p[2]);
                boolean jamaah = Boolean.parseBoolean(p[3].trim());
                boolean onTime = Boolean.parseBoolean(p[4].trim());
                String note = p.length >= 6 ? unescapeField(p[5]) : "";
                return new PrayerLogEntry(id, ts, slot, jamaah, onTime, note);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Core & Extended Salah State
    // -------------------------------------------------------------------------

    private final boolean[] todayPrayers = new boolean[PRAYERS_PER_DAY];
    private LocalDate checklistDate;
    private int congregationCount;
    private int onTimeCount;
    private int fullDaysCompleted;
    private String reflectionNote;

    private final List<PrayerLogEntry> prayerHistory = new ArrayList<>();
    private final EnumMap<PrayerSlot, Integer> slotCounts = new EnumMap<>(PrayerSlot.class);
    private final Map<LocalDate, Integer> dailyPrayerCounts = new LinkedHashMap<>();

    public SalahPillar() throws InvalidDataException {
        this(DEFAULT_WEEKLY_PRAYER_TARGET, 0.0, 0);
    }

    public SalahPillar(double weeklyPrayerTarget, double completedPrayers, int streakDays)
            throws InvalidDataException {
        super("SALAH", "Salah", "Spiritual Anchor", weeklyPrayerTarget, completedPrayers, streakDays);
        this.checklistDate = LocalDate.now();
        this.congregationCount = 0;
        this.onTimeCount = 0;
        this.fullDaysCompleted = 0;
        this.reflectionNote = "";
        initializeSlotCounts();
    }

    private void initializeSlotCounts() {
        for (PrayerSlot slot : PrayerSlot.values()) {
            slotCounts.put(slot, 0);
        }
    }

    public static String[] getPrayerNames() {
        return PRAYER_NAMES.clone();
    }

    // -------------------------------------------------------------------------
    // Daily Checklist & Prayer Logging Methods
    // -------------------------------------------------------------------------

    public boolean[] getTodayPrayers() {
        rolloverChecklistIfNewDay();
        return todayPrayers.clone();
    }

    public int getTodayCompletedCount() {
        rolloverChecklistIfNewDay();
        int count = 0;
        for (boolean checked : todayPrayers) {
            if (checked) count++;
        }
        return count;
    }

    public boolean isPrayerCompletedToday(PrayerSlot slot) {
        rolloverChecklistIfNewDay();
        if (slot == null) return false;
        return todayPrayers[slot.getIndex()];
    }

    public boolean isAllFivePrayersCompletedToday() {
        return getTodayCompletedCount() == PRAYERS_PER_DAY;
    }

    public void saveTodayPrayers(boolean[] states) throws InvalidDataException {
        saveTodayPrayers(states, false, true, "");
    }

    public void saveTodayPrayers(
            boolean[] states,
            boolean inCongregation,
            boolean onTime,
            String note
    ) throws InvalidDataException {
        if (states == null || states.length != PRAYERS_PER_DAY) {
            throw InvalidDataException.invalidFormat(
                    "todayPrayers",
                    states == null ? "null" : "length " + states.length,
                    "boolean array of length 5 (Fajr, Dhuhr, Asr, Maghrib, Isha)",
                    null
            );
        }

        rolloverChecklistIfNewDay();
        int previousChecked = getTodayCompletedCount();
        int newChecked = 0;

        for (int i = 0; i < PRAYERS_PER_DAY; i++) {
            boolean wasChecked = todayPrayers[i];
            boolean nowChecked = states[i];
            todayPrayers[i] = nowChecked;
            if (nowChecked) {
                newChecked++;
                if (!wasChecked) {
                    PrayerSlot slot = PrayerSlot.fromIndex(i);
                    slotCounts.put(slot, slotCounts.getOrDefault(slot, 0) + 1);
                    if (inCongregation) congregationCount++;
                    if (onTime) onTimeCount++;
                    recordHistoryEntry(new PrayerLogEntry(slot, inCongregation, onTime, note));
                }
            }
        }

        int delta = newChecked - previousChecked;
        if (delta > 0) {
            addProgress(delta);
        } else if (delta < 0) {
            double adjusted = Math.max(0.0, getCurrentValue() + delta);
            setCurrentValue(adjusted);
        }

        LocalDate today = LocalDate.now();
        dailyPrayerCounts.put(today, newChecked);

        if (newChecked == PRAYERS_PER_DAY && previousChecked < PRAYERS_PER_DAY) {
            fullDaysCompleted++;
            incrementStreak();
        } else if (newChecked > previousChecked && getStreakDays() == 0) {
            incrementStreak();
        }

        if (note != null && !note.isBlank()) {
            this.reflectionNote = note.trim().replace("|", "/");
        }
        touchUpdatedAt();
    }

    public void logPrayers(int count) throws InvalidDataException {
        logPrayers(count, false, true, "Quick prayer log");
    }

    public void logPrayers(int count, boolean inCongregation, boolean onTime, String note)
            throws InvalidDataException {
        if (count <= 0 || count > 25) {
            throw InvalidDataException.outOfRange(
                    "prayers to log",
                    count,
                    1,
                    25,
                    "prayers"
            );
        }

        rolloverChecklistIfNewDay();
        addProgress(count);

        int remainingToCheck = count;
        for (int i = 0; i < PRAYERS_PER_DAY && remainingToCheck > 0; i++) {
            if (!todayPrayers[i]) {
                todayPrayers[i] = true;
                remainingToCheck--;
                PrayerSlot slot = PrayerSlot.fromIndex(i);
                slotCounts.put(slot, slotCounts.getOrDefault(slot, 0) + 1);
                recordHistoryEntry(new PrayerLogEntry(slot, inCongregation, onTime, note));
            }
        }

        // If all 5 daily boxes were already checked, still record extra/Nafl/Qada prayers in history
        for (int extra = 0; extra < remainingToCheck; extra++) {
            PrayerSlot fallbackSlot = PrayerSlot.fromIndex(extra % PRAYERS_PER_DAY);
            slotCounts.put(fallbackSlot, slotCounts.getOrDefault(fallbackSlot, 0) + 1);
            recordHistoryEntry(new PrayerLogEntry(fallbackSlot, inCongregation, onTime, note));
        }

        if (inCongregation) {
            congregationCount += count;
        }
        if (onTime) {
            onTimeCount += count;
        }

        LocalDate today = LocalDate.now();
        int todayTotal = getTodayCompletedCount();
        dailyPrayerCounts.put(today, Math.max(dailyPrayerCounts.getOrDefault(today, 0), todayTotal));

        if (todayTotal == PRAYERS_PER_DAY) {
            fullDaysCompleted++;
        }
        incrementStreak();
        touchUpdatedAt();
    }

    private void rolloverChecklistIfNewDay() {
        LocalDate today = LocalDate.now();
        if (checklistDate == null) {
            checklistDate = today;
            return;
        }
        if (!checklistDate.equals(today)) {
            for (int i = 0; i < PRAYERS_PER_DAY; i++) {
                todayPrayers[i] = false;
            }
            checklistDate = today;
        }
    }

    private void recordHistoryEntry(PrayerLogEntry entry) {
        if (entry == null) return;
        prayerHistory.add(entry);
        while (prayerHistory.size() > MAX_HISTORY_ENTRIES) {
            prayerHistory.remove(0);
        }
    }

    @Override
    public void resetWeeklyProgress() {
        super.resetWeeklyProgress();
        for (int i = 0; i < PRAYERS_PER_DAY; i++) {
            todayPrayers[i] = false;
        }
        checklistDate = LocalDate.now();
        congregationCount = 0;
        onTimeCount = 0;
        fullDaysCompleted = 0;
        dailyPrayerCounts.clear();
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Scoring, Analytics, Status & Guidance
    // -------------------------------------------------------------------------

    @Override
    public double calculateScoreOutOf25() {
        double ratio = getCompletionRatio();
        double baseScore = ratio * 21.0;
        double streakBonus = Math.min(2.0, getStreakDays() * 0.25);
        double punctualityBonus = 0.0;
        double totalLogged = Math.max(1.0, getCurrentValue());
        if (getCurrentValue() > 0.0) {
            double onTimeRatio = Math.min(1.0, (double) onTimeCount / totalLogged);
            double jamaahRatio = Math.min(1.0, (double) congregationCount / totalLogged);
            punctualityBonus = (onTimeRatio * 1.2) + (jamaahRatio * 0.8);
        }
        double score = clamp(baseScore + streakBonus + punctualityBonus, 0.0, MAX_PILLAR_SCORE);
        return Math.round(score * 10.0) / 10.0;
    }

    public int getCongregationCount() {
        return congregationCount;
    }

    public int getOnTimeCount() {
        return onTimeCount;
    }

    public int getFullDaysCompleted() {
        return fullDaysCompleted;
    }

    public String getReflectionNote() {
        return reflectionNote;
    }

    public void setReflectionNote(String reflectionNote) {
        this.reflectionNote = reflectionNote == null ? "" : reflectionNote.trim().replace("|", "/");
        touchUpdatedAt();
    }

    public PrayerSlot getMostConsistentPrayerSlot() {
        PrayerSlot best = null;
        int maxCount = -1;
        for (Map.Entry<PrayerSlot, Integer> entry : slotCounts.entrySet()) {
            if (entry.getValue() > maxCount) {
                maxCount = entry.getValue();
                best = entry.getKey();
            }
        }
        return maxCount > 0 ? best : null;
    }

    public PrayerSlot getWeakestPrayerSlot() {
        PrayerSlot weakest = PrayerSlot.FAJR;
        int minCount = Integer.MAX_VALUE;
        for (PrayerSlot slot : PrayerSlot.values()) {
            int count = slotCounts.getOrDefault(slot, 0);
            if (count < minCount) {
                minCount = count;
                weakest = slot;
            }
        }
        return weakest;
    }

    public Map<DayOfWeek, Integer> getPrayersByDayOfWeek() {
        Map<DayOfWeek, Integer> map = new LinkedHashMap<>();
        for (DayOfWeek dow : DayOfWeek.values()) {
            map.put(dow, 0);
        }
        for (PrayerLogEntry entry : prayerHistory) {
            DayOfWeek dow = entry.getDate().getDayOfWeek();
            map.put(dow, map.get(dow) + 1);
        }
        return map;
    }

    public String getTodayChecklistSummary() {
        rolloverChecklistIfNewDay();
        List<String> done = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        for (int i = 0; i < PRAYERS_PER_DAY; i++) {
            if (todayPrayers[i]) {
                done.add(PRAYER_NAMES[i]);
            } else {
                pending.add(PRAYER_NAMES[i]);
            }
        }
        String doneText = done.isEmpty() ? "None" : String.join(", ", done);
        String pendingText = pending.isEmpty() ? "All 5 complete" : String.join(", ", pending);
        return String.format(
                Locale.ROOT,
                "Today (%d/5): %s | Remaining: %s",
                done.size(),
                doneText,
                pendingText
        );
    }

    @Override
    public String getUnitLabel() {
        return "prayers";
    }

    @Override
    public String getStatusSummary() {
        rolloverChecklistIfNewDay();
        int todayDone = getTodayCompletedCount();
        return String.format(
                Locale.ROOT,
                "%.0f / %.0f prayers | Today: %d/5 | Streak: %d d",
                getCurrentValue(),
                getTargetValue(),
                todayDone,
                getStreakDays()
        );
    }

    @Override
    public String getGuidance() {
        rolloverChecklistIfNewDay();
        int todayDone = getTodayCompletedCount();
        double remaining = getRemainingToTarget();
        PrayerSlot weakest = getWeakestPrayerSlot();

        if (todayDone == PRAYERS_PER_DAY && remaining == 0.0) {
            return "All 5 prayers completed today and weekly target reached. Focus on unhurried focus (khushu), "
                    + "punctuality, and maintaining your " + getStreakDays() + "-day streak.";
        }
        if (todayDone < PRAYERS_PER_DAY) {
            String nextSlot = PRAYER_NAMES[firstUncheckedIndex()];
            return String.format(
                    Locale.ROOT,
                    "Today is at %d/5 prayers (next up: %s). %.0f prayer(s) remaining toward your weekly target; "
                            + "pay extra attention to %s.",
                    todayDone,
                    nextSlot,
                    remaining,
                    weakest.getDisplayName()
            );
        }
        return String.format(
                Locale.ROOT,
                "All 5 daily prayers checked for today with %.0f prayer(s) remaining for the week. "
                        + "Keep building consistency on %s.",
                remaining,
                weakest.getDisplayName()
        );
    }

    private int firstUncheckedIndex() {
        for (int i = 0; i < PRAYERS_PER_DAY; i++) {
            if (!todayPrayers[i]) return i;
        }
        return 0;
    }

    public String formatDetailedReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== SALAH PILLAR DETAILED REPORT ===\n");
        sb.append(String.format(
                Locale.ROOT,
                "Weekly Progress: %.0f / %.0f prayers (%.1f%%) | Score: %.1f / 25.0 | Streak: %d d (Best: %d d)%n",
                getCurrentValue(),
                getTargetValue(),
                getCompletionPercent(),
                calculateScoreOutOf25(),
                getStreakDays(),
                getBestStreakDays()
        ));
        sb.append(getTodayChecklistSummary()).append("\n");
        sb.append(String.format(
                Locale.ROOT,
                "Full 5/5 Days: %d | On-Time Logs: %d | Jama'ah Logs: %d%n",
                fullDaysCompleted,
                onTimeCount,
                congregationCount
        ));
        if (!reflectionNote.isBlank()) {
            sb.append("Reflection: ").append(reflectionNote).append("\n");
        }
        if (!prayerHistory.isEmpty()) {
            sb.append("\nRecent Prayer Logs:\n");
            int start = Math.max(0, prayerHistory.size() - 6);
            for (int i = prayerHistory.size() - 1; i >= start; i--) {
                sb.append("  - ").append(prayerHistory.get(i).toCompactSummary()).append("\n");
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Storage Serialization (Backward-Compatible Core + Extended State)
    // -------------------------------------------------------------------------

    @Override
    public String toStorageString() {
        StringBuilder flags = new StringBuilder(PRAYERS_PER_DAY);
        for (boolean b : todayPrayers) {
            flags.append(b ? '1' : '0');
        }
        return String.format(
                Locale.ROOT,
                "SALAH|%.2f|%.2f|%d|%s",
                getTargetValue(),
                getCurrentValue(),
                getStreakDays(),
                flags
        );
    }

    public String toExtendedStorageString() {
        StringBuilder flags = new StringBuilder(PRAYERS_PER_DAY);
        for (boolean b : todayPrayers) {
            flags.append(b ? '1' : '0');
        }
        String historyPayload = prayerHistory.stream()
                .map(PrayerLogEntry::serialize)
                .collect(Collectors.joining(";"));

        return String.join(
                "|",
                "SALAH_EXT",
                format2(getTargetValue()),
                format2(getCurrentValue()),
                Integer.toString(getStreakDays()),
                flags.toString(),
                checklistDate != null ? checklistDate.format(DATE_FORMATTER) : LocalDate.now().format(DATE_FORMATTER),
                Integer.toString(congregationCount),
                Integer.toString(onTimeCount),
                Integer.toString(fullDaysCompleted),
                escapePipe(reflectionNote),
                escapePipe(historyPayload)
        );
    }

    public static SalahPillar fromStorageString(String[] parts) throws InvalidDataException {
        if (parts == null || parts.length < 5) {
            throw InvalidDataException.corruptedStorage(
                    "SalahPillar",
                    "Invalid SALAH storage record; expected at least 5 fields.",
                    null
            );
        }
        try {
            double target = Double.parseDouble(parts[1].trim());
            double current = Double.parseDouble(parts[2].trim());
            int streak = Integer.parseInt(parts[3].trim());
            SalahPillar pillar = new SalahPillar(target, current, streak);

            String flagStr = parts[4].trim();
            boolean[] loadedFlags = new boolean[PRAYERS_PER_DAY];
            for (int i = 0; i < PRAYERS_PER_DAY && i < flagStr.length(); i++) {
                char c = flagStr.charAt(i);
                loadedFlags[i] = (c == '1' || c == 'T' || c == 't');
            }
            System.arraycopy(loadedFlags, 0, pillar.todayPrayers, 0, PRAYERS_PER_DAY);
            return pillar;
        } catch (NumberFormatException ex) {
            throw InvalidDataException.corruptedStorage(
                    "SalahPillar",
                    "Failed to parse numeric fields in SALAH storage record.",
                    ex
            );
        }
    }

    public static SalahPillar fromExtendedStorageString(String serialized) throws InvalidDataException {
        if (serialized == null || serialized.isBlank()) {
            throw InvalidDataException.corruptedStorage("SalahPillar", "Empty SALAH extended record.", null);
        }
        String[] parts = serialized.split("\\|", -1);
        int offset = "SALAH_EXT".equalsIgnoreCase(parts[0].trim()) ? 1 : 0;
        if (parts.length < offset + 4) {
            throw InvalidDataException.corruptedStorage("SalahPillar", "Missing core SALAH fields.", null);
        }

        try {
            double target = Double.parseDouble(parts[offset].trim());
            double current = Double.parseDouble(parts[offset + 1].trim());
            int streak = Integer.parseInt(parts[offset + 2].trim());
            SalahPillar pillar = new SalahPillar(target, current, streak);

            if (parts.length > offset + 3) {
                String flagStr = parts[offset + 3].trim();
                for (int i = 0; i < PRAYERS_PER_DAY && i < flagStr.length(); i++) {
                    pillar.todayPrayers[i] = flagStr.charAt(i) == '1';
                }
            }
            if (parts.length > offset + 4 && !parts[offset + 4].isBlank()) {
                pillar.checklistDate = LocalDate.parse(parts[offset + 4].trim(), DATE_FORMATTER);
            }
            if (parts.length > offset + 5) {
                pillar.congregationCount = Math.max(0, Integer.parseInt(parts[offset + 5].trim()));
            }
            if (parts.length > offset + 6) {
                pillar.onTimeCount = Math.max(0, Integer.parseInt(parts[offset + 6].trim()));
            }
            if (parts.length > offset + 7) {
                pillar.fullDaysCompleted = Math.max(0, Integer.parseInt(parts[offset + 7].trim()));
            }
            if (parts.length > offset + 8) {
                pillar.reflectionNote = unescapePipe(parts[offset + 8]);
            }
            if (parts.length > offset + 9 && !parts[offset + 9].isBlank()) {
                for (String token : unescapePipe(parts[offset + 9]).split(";")) {
                    PrayerLogEntry entry = PrayerLogEntry.deserialize(token);
                    if (entry != null) {
                        pillar.prayerHistory.add(entry);
                        pillar.slotCounts.put(
                                entry.getSlot(),
                                pillar.slotCounts.getOrDefault(entry.getSlot(), 0) + 1
                        );
                        pillar.dailyPrayerCounts.put(
                                entry.getDate(),
                                pillar.dailyPrayerCounts.getOrDefault(entry.getDate(), 0) + 1
                        );
                    }
                }
            }
            return pillar;
        } catch (Exception ex) {
            throw InvalidDataException.corruptedStorage("SalahPillar", "Corrupted SALAH extended record.", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Collection Accessors & Formatting Helpers
    // -------------------------------------------------------------------------

    public List<PrayerLogEntry> getPrayerHistory() {
        return Collections.unmodifiableList(prayerHistory);
    }

    public Map<PrayerSlot, Integer> getSlotCounts() {
        return Collections.unmodifiableMap(slotCounts);
    }

    public Map<LocalDate, Integer> getDailyPrayerCounts() {
        Map<LocalDate, Integer> sorted = new LinkedHashMap<>();
        dailyPrayerCounts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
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
        return "SalahPillar{" +
                "current=" + getCurrentValue() +
                ", target=" + getTargetValue() +
                ", streak=" + getStreakDays() +
                ", todayDone=" + getTodayCompletedCount() + "/5" +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SalahPillar that)) return false;
        if (!super.equals(o)) return false;
        return congregationCount == that.congregationCount
                && onTimeCount == that.onTimeCount
                && Objects.equals(checklistDate, that.checklistDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), checklistDate, congregationCount, onTimeCount);
    }
}
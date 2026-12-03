package model;

import exception.InvalidDataException;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable historical snapshot representing a finalized weekly cycle in {@code PrimeSelf}.
 *
 * <p>Stores the week index, finalization date/timestamp, individual pillar scores on a
 * 0.0-25.0 scale, composite weekly score on a 0.0-100.0 scale, tier/rank label,
 * archived body metrics (BMI, category, weight), optional pillar progress/streak
 * summaries, and storage serialization support.</p>
 */
public final class WeeklyRecord implements Serializable, Comparable<WeeklyRecord> {

    private static final long serialVersionUID = 2L;

    public static final double MIN_PILLAR_SCORE = 0.0;
    public static final double MAX_PILLAR_SCORE = 25.0;
    public static final double MAX_TOTAL_SCORE = 100.0;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /**
     * Weekly performance tiers derived from the composite 0-100 weekly score.
     */
    public enum PerformanceTier {
        RECOVERY("Recovery Tier", 0.0, 39.9, "Rebuild consistency and clear small daily wins."),
        FOUNDATION("Foundation Tier", 40.0, 59.9, "Steady baseline; lock in daily habits across pillars."),
        MOMENTUM("Momentum Tier", 60.0, 79.9, "Strong weekly rhythm; push depth and quality."),
        PRIME("Prime Tier", 80.0, 100.0, "High-discipline week; sustain balance without burnout.");

        private final String rankLabel;
        private final double minScore;
        private final double maxScore;
        private final String summaryNote;

        PerformanceTier(String rankLabel, double minScore, double maxScore, String summaryNote) {
            this.rankLabel = rankLabel;
            this.minScore = minScore;
            this.maxScore = maxScore;
            this.summaryNote = summaryNote;
        }

        public String getRankLabel() {
            return rankLabel;
        }

        public double getMinScore() {
            return minScore;
        }

        public double getMaxScore() {
            return maxScore;
        }

        public String getSummaryNote() {
            return summaryNote;
        }

        public static PerformanceTier fromTotalScore(double totalScore) {
            double clamped = clamp(totalScore, 0.0, MAX_TOTAL_SCORE);
            if (clamped >= 80.0) return PRIME;
            if (clamped >= 60.0) return MOMENTUM;
            if (clamped >= 40.0) return FOUNDATION;
            return RECOVERY;
        }

        public static PerformanceTier fromRankLabel(String rawLabel, double fallbackTotalScore) {
            if (rawLabel != null && !rawLabel.isBlank()) {
                String norm = rawLabel.trim().toUpperCase(Locale.ROOT);
                for (PerformanceTier tier : values()) {
                    if (tier.rankLabel.toUpperCase(Locale.ROOT).equals(norm) || tier.name().equals(norm)) {
                        return tier;
                    }
                }
                if (norm.contains("PRIME")) return PRIME;
                if (norm.contains("MOMENTUM")) return MOMENTUM;
                if (norm.contains("FOUNDATION")) return FOUNDATION;
                if (norm.contains("RECOVERY")) return RECOVERY;
            }
            return fromTotalScore(fallbackTotalScore);
        }
    }

    private final int weekNumber;
    private final LocalDate finalizedDate;
    private final LocalDateTime finalizedAt;

    private final double salahScore;
    private final double fitnessScore;
    private final double studyScore;
    private final double mindsetScore;
    private final double totalScore;

    private final double bmiAtArchive;
    private final String bmiCategoryAtArchive;
    private final double weightKgAtArchive;
    private final String rankLabel;

    private final double salahProgress;
    private final double fitnessProgress;
    private final double studyProgress;
    private final double mindsetProgress;
    private final int maxStreakAtArchive;
    private final String archiveNote;

    public WeeklyRecord(
            int weekNumber,
            LocalDate finalizedDate,
            double salahScore,
            double fitnessScore,
            double studyScore,
            double mindsetScore,
            double totalScore,
            double bmiAtArchive,
            String bmiCategoryAtArchive,
            String rankLabel
    ) {
        this(
                weekNumber,
                finalizedDate,
                finalizedDate != null ? finalizedDate.atStartOfDay() : LocalDateTime.now(),
                salahScore,
                fitnessScore,
                studyScore,
                mindsetScore,
                totalScore,
                bmiAtArchive,
                bmiCategoryAtArchive,
                0.0,
                rankLabel,
                0.0,
                0.0,
                0.0,
                0.0,
                0,
                ""
        );
    }

    public WeeklyRecord(
            int weekNumber,
            LocalDate finalizedDate,
            LocalDateTime finalizedAt,
            double salahScore,
            double fitnessScore,
            double studyScore,
            double mindsetScore,
            double totalScore,
            double bmiAtArchive,
            String bmiCategoryAtArchive,
            double weightKgAtArchive,
            String rankLabel,
            double salahProgress,
            double fitnessProgress,
            double studyProgress,
            double mindsetProgress,
            int maxStreakAtArchive,
            String archiveNote
    ) {
        this.weekNumber = Math.max(1, weekNumber);
        this.finalizedDate = finalizedDate != null ? finalizedDate : LocalDate.now();
        this.finalizedAt = finalizedAt != null ? finalizedAt : this.finalizedDate.atStartOfDay();

        this.salahScore = round1(clamp(salahScore, MIN_PILLAR_SCORE, MAX_PILLAR_SCORE));
        this.fitnessScore = round1(clamp(fitnessScore, MIN_PILLAR_SCORE, MAX_PILLAR_SCORE));
        this.studyScore = round1(clamp(studyScore, MIN_PILLAR_SCORE, MAX_PILLAR_SCORE));
        this.mindsetScore = round1(clamp(mindsetScore, MIN_PILLAR_SCORE, MAX_PILLAR_SCORE));

        double computedSum = round1(clamp(
                this.salahScore + this.fitnessScore + this.studyScore + this.mindsetScore,
                0.0,
                MAX_TOTAL_SCORE
        ));
        this.totalScore = (totalScore > 0.0 || computedSum == 0.0)
                ? round1(clamp(totalScore, 0.0, MAX_TOTAL_SCORE))
                : computedSum;

        this.bmiAtArchive = round1(Math.max(0.0, bmiAtArchive));
        this.bmiCategoryAtArchive = (bmiCategoryAtArchive == null || bmiCategoryAtArchive.isBlank())
                ? "Unrecorded"
                : bmiCategoryAtArchive.trim();
        this.weightKgAtArchive = round1(Math.max(0.0, weightKgAtArchive));

        PerformanceTier tier = PerformanceTier.fromRankLabel(rankLabel, this.totalScore);
        this.rankLabel = (rankLabel == null || rankLabel.isBlank())
                ? tier.getRankLabel()
                : rankLabel.trim();

        this.salahProgress = round2(Math.max(0.0, salahProgress));
        this.fitnessProgress = round2(Math.max(0.0, fitnessProgress));
        this.studyProgress = round2(Math.max(0.0, studyProgress));
        this.mindsetProgress = round2(Math.max(0.0, mindsetProgress));
        this.maxStreakAtArchive = Math.max(0, maxStreakAtArchive);
        this.archiveNote = archiveNote == null ? "" : archiveNote.trim().replace("|", "/").replace("\n", " ");
    }

    public static WeeklyRecord fromPillars(
            int weekNumber,
            SalahPillar salah,
            FitnessPillar fitness,
            StudyPillar study,
            MindsetPillar mindset,
            String note
    ) {
        double sScore = salah != null ? salah.calculateScoreOutOf25() : 0.0;
        double fScore = fitness != null ? fitness.calculateScoreOutOf25() : 0.0;
        double stScore = study != null ? study.calculateScoreOutOf25() : 0.0;
        double mScore = mindset != null ? mindset.calculateScoreOutOf25() : 0.0;

        double sum = round1(clamp(sScore + fScore + stScore + mScore, 0.0, MAX_TOTAL_SCORE));
        PerformanceTier tier = PerformanceTier.fromTotalScore(sum);

        double bmi = fitness != null ? fitness.calculateBmi() : 0.0;
        String bmiCat = fitness != null ? fitness.getBmiCategory() : "Unrecorded";
        double weight = fitness != null ? fitness.getWeightKg() : 0.0;

        double sProg = salah != null ? salah.getCurrentValue() : 0.0;
        double fProg = fitness != null ? fitness.getCurrentValue() : 0.0;
        double stProg = study != null ? study.getCurrentValue() : 0.0;
        double mProg = mindset != null ? mindset.getCurrentValue() : 0.0;

        int maxStreak = 0;
        if (salah != null) maxStreak = Math.max(maxStreak, salah.getStreakDays());
        if (fitness != null) maxStreak = Math.max(maxStreak, fitness.getStreakDays());
        if (study != null) maxStreak = Math.max(maxStreak, study.getStreakDays());
        if (mindset != null) maxStreak = Math.max(maxStreak, mindset.getStreakDays());

        return new WeeklyRecord(
                weekNumber,
                LocalDate.now(),
                LocalDateTime.now(),
                sScore,
                fScore,
                stScore,
                mScore,
                sum,
                bmi,
                bmiCat,
                weight,
                tier.getRankLabel(),
                sProg,
                fProg,
                stProg,
                mProg,
                maxStreak,
                note
        );
    }

    // -------------------------------------------------------------------------
    // Core Accessors Used by UI & Service
    // -------------------------------------------------------------------------

    public int getWeekNumber() {
        return weekNumber;
    }

    public LocalDate getFinalizedDate() {
        return finalizedDate;
    }

    public LocalDateTime getFinalizedAt() {
        return finalizedAt;
    }

    public double getSalahScore() {
        return salahScore;
    }

    public double getFitnessScore() {
        return fitnessScore;
    }

    public double getStudyScore() {
        return studyScore;
    }

    public double getMindsetScore() {
        return mindsetScore;
    }

    public double getTotalScore() {
        return totalScore;
    }

    public double getBmiAtArchive() {
        return bmiAtArchive;
    }

    public String getBmiCategoryAtArchive() {
        return bmiCategoryAtArchive;
    }

    public double getWeightKgAtArchive() {
        return weightKgAtArchive;
    }

    public String getRankLabel() {
        return rankLabel;
    }

    public PerformanceTier getPerformanceTier() {
        return PerformanceTier.fromRankLabel(rankLabel, totalScore);
    }

    public double getSalahProgress() {
        return salahProgress;
    }

    public double getFitnessProgress() {
        return fitnessProgress;
    }

    public double getStudyProgress() {
        return studyProgress;
    }

    public double getMindsetProgress() {
        return mindsetProgress;
    }

    public int getMaxStreakAtArchive() {
        return maxStreakAtArchive;
    }

    public String getArchiveNote() {
        return archiveNote;
    }

    // -------------------------------------------------------------------------
    // Analytics, Table Rows & Summaries
    // -------------------------------------------------------------------------

    public String getStrongestPillarName() {
        String bestName = "Salah";
        double bestScore = salahScore;
        if (fitnessScore > bestScore) {
            bestScore = fitnessScore;
            bestName = "Fitness";
        }
        if (studyScore > bestScore) {
            bestScore = studyScore;
            bestName = "Study";
        }
        if (mindsetScore > bestScore) {
            bestScore = mindsetScore;
            bestName = "Mindset";
        }
        return bestName;
    }

    public String getWeakestPillarName() {
        String weakestName = "Salah";
        double lowestScore = salahScore;
        if (fitnessScore < lowestScore) {
            lowestScore = fitnessScore;
            weakestName = "Fitness";
        }
        if (studyScore < lowestScore) {
            lowestScore = studyScore;
            weakestName = "Study";
        }
        if (mindsetScore < lowestScore) {
            lowestScore = mindsetScore;
            weakestName = "Mindset";
        }
        return weakestName;
    }

    public double getScoreDeltaFrom(WeeklyRecord previous) {
        if (previous == null) {
            return 0.0;
        }
        return round1(this.totalScore - previous.totalScore);
    }

    public Object[] toTableRow() {
        return new Object[]{
                weekNumber,
                finalizedDate,
                String.format(Locale.ROOT, "%.1f", salahScore),
                String.format(Locale.ROOT, "%.1f", fitnessScore),
                String.format(Locale.ROOT, "%.1f", studyScore),
                String.format(Locale.ROOT, "%.1f", mindsetScore),
                String.format(Locale.ROOT, "%.1f", totalScore),
                String.format(Locale.ROOT, "%.1f (%s)", bmiAtArchive, bmiCategoryAtArchive),
                rankLabel
        };
    }

    public String formatSummaryLine() {
        return String.format(
                Locale.ROOT,
                "Week %d (%s): %.1f / 100 [%s] | S:%.1f F:%.1f St:%.1f M:%.1f | BMI %.1f (%s)",
                weekNumber,
                finalizedDate,
                totalScore,
                rankLabel,
                salahScore,
                fitnessScore,
                studyScore,
                mindsetScore,
                bmiAtArchive,
                bmiCategoryAtArchive
        );
    }

    public String formatDetailedCardText() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.ROOT,
                "=== WEEK %d RECORD (%s) ===%n",
                weekNumber,
                finalizedDate
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Composite Score: %.1f / 100.0 | Tier: %s | Top Pillar: %s | Focus Area: %s%n",
                totalScore,
                rankLabel,
                getStrongestPillarName(),
                getWeakestPillarName()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Pillar Scores (out of 25): Salah=%.1f | Fitness=%.1f | Study=%.1f | Mindset=%.1f%n",
                salahScore,
                fitnessScore,
                studyScore,
                mindsetScore
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Body Snapshot: BMI %.1f (%s)%s | Peak Streak: %d d%n",
                bmiAtArchive,
                bmiCategoryAtArchive,
                weightKgAtArchive > 0.0
                        ? String.format(Locale.ROOT, ", %.1f kg", weightKgAtArchive)
                        : "",
                maxStreakAtArchive
        ));
        if (!archiveNote.isBlank()) {
            sb.append("Note: ").append(archiveNote).append("\n");
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Storage Serialization
    // -------------------------------------------------------------------------

    /**
     * Compact pipe-delimited record format for weekly history storage.
     */
    public String toStorageString() {
        return String.join(
                "|",
                "WEEK_RECORD",
                Integer.toString(weekNumber),
                finalizedDate.format(DATE_FORMATTER),
                format1(salahScore),
                format1(fitnessScore),
                format1(studyScore),
                format1(mindsetScore),
                format1(totalScore),
                format1(bmiAtArchive),
                escapePipe(bmiCategoryAtArchive),
                escapePipe(rankLabel),
                format1(weightKgAtArchive),
                format2(salahProgress),
                format2(fitnessProgress),
                format2(studyProgress),
                format2(mindsetProgress),
                Integer.toString(maxStreakAtArchive),
                finalizedAt.format(TIMESTAMP_FORMATTER),
                escapePipe(archiveNote)
        );
    }

    public static WeeklyRecord fromStorageString(String line) throws InvalidDataException {
        if (line == null || line.isBlank()) {
            throw InvalidDataException.corruptedStorage("WeeklyRecord", "Empty weekly history line.", null);
        }
        String[] parts = line.split("\\|", -1);
        int offset = "WEEK_RECORD".equalsIgnoreCase(parts[0].trim()) ? 1 : 0;
        if (parts.length < offset + 10) {
            throw InvalidDataException.corruptedStorage(
                    "WeeklyRecord",
                    "Insufficient columns in weekly history line.",
                    null
            );
        }

        try {
            int wk = Integer.parseInt(parts[offset].trim());
            LocalDate date = LocalDate.parse(parts[offset + 1].trim(), DATE_FORMATTER);
            double s = Double.parseDouble(parts[offset + 2].trim());
            double f = Double.parseDouble(parts[offset + 3].trim());
            double st = Double.parseDouble(parts[offset + 4].trim());
            double m = Double.parseDouble(parts[offset + 5].trim());
            double tot = Double.parseDouble(parts[offset + 6].trim());
            double bmi = Double.parseDouble(parts[offset + 7].trim());
            String bmiCat = unescapePipe(parts[offset + 8].trim());
            String rank = unescapePipe(parts[offset + 9].trim());

            double weight = parts.length > offset + 10 && !parts[offset + 10].isBlank()
                    ? Double.parseDouble(parts[offset + 10].trim())
                    : 0.0;
            double sProg = parts.length > offset + 11 && !parts[offset + 11].isBlank()
                    ? Double.parseDouble(parts[offset + 11].trim())
                    : 0.0;
            double fProg = parts.length > offset + 12 && !parts[offset + 12].isBlank()
                    ? Double.parseDouble(parts[offset + 12].trim())
                    : 0.0;
            double stProg = parts.length > offset + 13 && !parts[offset + 13].isBlank()
                    ? Double.parseDouble(parts[offset + 13].trim())
                    : 0.0;
            double mProg = parts.length > offset + 14 && !parts[offset + 14].isBlank()
                    ? Double.parseDouble(parts[offset + 14].trim())
                    : 0.0;
            int streak = parts.length > offset + 15 && !parts[offset + 15].isBlank()
                    ? Integer.parseInt(parts[offset + 15].trim())
                    : 0;
            LocalDateTime ts = parts.length > offset + 16 && !parts[offset + 16].isBlank()
                    ? LocalDateTime.parse(parts[offset + 16].trim(), TIMESTAMP_FORMATTER)
                    : date.atStartOfDay();
            String note = parts.length > offset + 17
                    ? unescapePipe(parts[offset + 17])
                    : "";

            return new WeeklyRecord(
                    wk,
                    date,
                    ts,
                    s,
                    f,
                    st,
                    m,
                    tot,
                    bmi,
                    bmiCat,
                    weight,
                    rank,
                    sProg,
                    fProg,
                    stProg,
                    mProg,
                    streak,
                    note
            );
        } catch (Exception ex) {
            throw InvalidDataException.corruptedStorage(
                    "WeeklyRecord",
                    "Failed to parse weekly history record: " + line,
                    ex
            );
        }
    }

    public static List<WeeklyRecord> sortChronologically(List<WeeklyRecord> rawRecords) {
        if (rawRecords == null || rawRecords.isEmpty()) {
            return Collections.emptyList();
        }
        List<WeeklyRecord> copy = new ArrayList<>(rawRecords);
        copy.sort(Comparator.naturalOrder());
        return Collections.unmodifiableList(copy);
    }

    // -------------------------------------------------------------------------
    // Numeric & String Helpers
    // -------------------------------------------------------------------------

    private static double clamp(double value, double min, double max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static String format1(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String format2(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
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
    public int compareTo(WeeklyRecord other) {
        if (other == null) return 1;
        int wkCmp = Integer.compare(this.weekNumber, other.weekNumber);
        if (wkCmp != 0) return wkCmp;
        return this.finalizedAt.compareTo(other.finalizedAt);
    }

    @Override
    public String toString() {
        return "WeeklyRecord{" +
                "week=" + weekNumber +
                ", date=" + finalizedDate +
                ", totalScore=" + totalScore +
                ", rank='" + rankLabel + '\'' +
                ", bmi=" + bmiAtArchive +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WeeklyRecord that)) return false;
        return weekNumber == that.weekNumber
                && Double.compare(that.salahScore, salahScore) == 0
                && Double.compare(that.fitnessScore, fitnessScore) == 0
                && Double.compare(that.studyScore, studyScore) == 0
                && Double.compare(that.mindsetScore, mindsetScore) == 0
                && Double.compare(that.totalScore, totalScore) == 0
                && Double.compare(that.bmiAtArchive, bmiAtArchive) == 0
                && Objects.equals(finalizedDate, that.finalizedDate)
                && Objects.equals(bmiCategoryAtArchive, that.bmiCategoryAtArchive)
                && Objects.equals(rankLabel, that.rankLabel);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                weekNumber,
                finalizedDate,
                salahScore,
                fitnessScore,
                studyScore,
                mindsetScore,
                totalScore,
                bmiAtArchive,
                bmiCategoryAtArchive,
                rankLabel
        );
    }
}
package service;

import exception.InvalidDataException;
import exception.WeeklyCycleException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import model.FitnessPillar;
import model.MindsetPillar;
import model.Pillar;
import model.SalahPillar;
import model.StudyPillar;
import model.WeeklyRecord;
import model.WeeklyRecord.PerformanceTier;

/**
 * Core application service coordinating active pillars, weekly scoring and ranking,
 * actionable priority guidance, weekly cycle finalization/archiving, and file
 * persistence via {@link StorageManager} in {@code PrimeSelf}.
 */
public class PrimeSelfService {

    public static final double MAX_TOTAL_SCORE = 100.0;
    public static final int MIN_WEEK_NUMBER = 1;
    public static final int MAX_WEEK_NUMBER = 10_000;

    private final StorageManager storageManager;
    private final List<Integer> finalizedWeeks = new ArrayList<>();
    private final List<WeeklyRecord> history = new ArrayList<>();

    private int currentWeek;
    private SalahPillar salahPillar;
    private FitnessPillar fitnessPillar;
    private StudyPillar studyPillar;
    private MindsetPillar mindsetPillar;

    public PrimeSelfService() throws InvalidDataException {
        this(new StorageManager());
    }

    public PrimeSelfService(StorageManager storageManager) throws InvalidDataException {
        this.storageManager = storageManager != null ? storageManager : new StorageManager();
        loadOrInitializeState();
    }

    // -------------------------------------------------------------------------
    // State Initialization, Persistence & Recovery
    // -------------------------------------------------------------------------

    private void loadOrInitializeState() throws InvalidDataException {
        StorageManager.ActiveStateSnapshot snapshot = storageManager.loadActiveState();
        this.currentWeek = clampWeek(snapshot.getCurrentWeek());
        this.salahPillar = snapshot.getSalahPillar();
        this.fitnessPillar = snapshot.getFitnessPillar();
        this.studyPillar = snapshot.getStudyPillar();
        this.mindsetPillar = snapshot.getMindsetPillar();

        this.finalizedWeeks.clear();
        this.finalizedWeeks.addAll(snapshot.getFinalizedWeeks());

        this.history.clear();
        this.history.addAll(WeeklyRecord.sortChronologically(storageManager.loadHistory()));

        for (WeeklyRecord rec : this.history) {
            if (!this.finalizedWeeks.contains(rec.getWeekNumber())) {
                this.finalizedWeeks.add(rec.getWeekNumber());
            }
        }
        Collections.sort(this.finalizedWeeks);

        // Ensure currentWeek is strictly ahead of any already-archived week
        int highestArchived = this.history.isEmpty()
                ? 0
                : this.history.get(this.history.size() - 1).getWeekNumber();
        if (this.currentWeek <= highestArchived) {
            this.currentWeek = clampWeek(highestArchived + 1);
            persistStateQuietly();
        }
    }

    public void saveState() throws InvalidDataException {
        StorageManager.ActiveStateSnapshot snapshot = new StorageManager.ActiveStateSnapshot(
                currentWeek,
                salahPillar,
                fitnessPillar,
                studyPillar,
                mindsetPillar,
                finalizedWeeks
        );
        storageManager.saveActiveState(snapshot);
    }

    private void persistStateQuietly() {
        try {
            saveState();
        } catch (InvalidDataException ignored) {
            // Surface errors on explicit user actions
        }
    }

    public void reloadFromStorage() throws InvalidDataException {
        loadOrInitializeState();
    }

    public void resetActiveWeekProgress() throws InvalidDataException {
        salahPillar.resetWeeklyProgress();
        fitnessPillar.resetWeeklyProgress();
        studyPillar.resetWeeklyProgress();
        mindsetPillar.resetWeeklyProgress();
        saveState();
    }

    public void factoryResetAllData() throws InvalidDataException, WeeklyCycleException {
        StorageManager.ActiveStateSnapshot defaults = storageManager.createDefaultSnapshot();
        this.currentWeek = defaults.getCurrentWeek();
        this.salahPillar = defaults.getSalahPillar();
        this.fitnessPillar = defaults.getFitnessPillar();
        this.studyPillar = defaults.getStudyPillar();
        this.mindsetPillar = defaults.getMindsetPillar();
        this.finalizedWeeks.clear();
        this.history.clear();

        storageManager.saveActiveState(defaults);
        storageManager.saveAllWeeklyRecords(Collections.emptyList());
    }

    public StorageManager getStorageManager() {
        return storageManager;
    }

    public StorageManager.StorageHealthReport inspectStorageHealth() {
        return storageManager.inspectHealth();
    }

    // -------------------------------------------------------------------------
    // Pillar & Cycle Accessors
    // -------------------------------------------------------------------------

    public int getCurrentWeek() {
        return currentWeek;
    }

    public SalahPillar getSalahPillar() {
        return salahPillar;
    }

    public FitnessPillar getFitnessPillar() {
        return fitnessPillar;
    }

    public StudyPillar getStudyPillar() {
        return studyPillar;
    }

    public MindsetPillar getMindsetPillar() {
        return mindsetPillar;
    }

    public List<Pillar> getAllPillars() {
        return List.of(salahPillar, fitnessPillar, studyPillar, mindsetPillar);
    }

    public List<WeeklyRecord> getHistory() {
        return Collections.unmodifiableList(history);
    }

    public List<Integer> getFinalizedWeeks() {
        return Collections.unmodifiableList(finalizedWeeks);
    }

    // -------------------------------------------------------------------------
    // Scoring, Rank & Priority Guidance
    // -------------------------------------------------------------------------

    public double getTotalScoreOutOf100() {
        double raw = salahPillar.calculateScoreOutOf25()
                + fitnessPillar.calculateScoreOutOf25()
                + studyPillar.calculateScoreOutOf25()
                + mindsetPillar.calculateScoreOutOf25();
        double clamped = Math.max(0.0, Math.min(MAX_TOTAL_SCORE, raw));
        return Math.round(clamped * 10.0) / 10.0;
    }

    public String getOverallRank() {
        return PerformanceTier.fromTotalScore(getTotalScoreOutOf100()).getRankLabel();
    }

    public PerformanceTier getPerformanceTier() {
        return PerformanceTier.fromTotalScore(getTotalScoreOutOf100());
    }

    public Pillar getLowestScoringPillar() {
        Pillar lowest = salahPillar;
        double minScore = salahPillar.calculateScoreOutOf25();

        for (Pillar candidate : List.of(fitnessPillar, studyPillar, mindsetPillar)) {
            double s = candidate.calculateScoreOutOf25();
            if (s < minScore) {
                minScore = s;
                lowest = candidate;
            }
        }
        return lowest;
    }

    public Pillar getHighestScoringPillar() {
        Pillar highest = salahPillar;
        double maxScore = salahPillar.calculateScoreOutOf25();

        for (Pillar candidate : List.of(fitnessPillar, studyPillar, mindsetPillar)) {
            double s = candidate.calculateScoreOutOf25();
            if (s > maxScore) {
                maxScore = s;
                highest = candidate;
            }
        }
        return highest;
    }

    public String getPriorityGuidance() {
        Pillar lowest = getLowestScoringPillar();
        double total = getTotalScoreOutOf100();
        String tierNote = getPerformanceTier().getSummaryNote();

        return String.format(
                Locale.ROOT,
                "Week %d Score: %.1f / 100 (%s — %s) | Priority Focus [%s: %.1f/25]: %s",
                currentWeek,
                total,
                getOverallRank(),
                tierNote,
                lowest.getDisplayName(),
                lowest.calculateScoreOutOf25(),
                lowest.getGuidance()
        );
    }

    public String formatWeeklyExecutiveSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.ROOT,
                "=== PRIMESELF WEEK %d EXECUTIVE SUMMARY ===%n",
                currentWeek
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Total Score: %.1f / 100.0 | Rank: %s | Archived Weeks: %d%n",
                getTotalScoreOutOf100(),
                getOverallRank(),
                history.size()
        ));
        for (Pillar p : getAllPillars()) {
            sb.append(String.format(
                    Locale.ROOT,
                    "  - %-8s: %5.1f / 25.0 pts (%5.1f%%) | %s%n",
                    p.getDisplayName(),
                    p.calculateScoreOutOf25(),
                    p.getCompletionPercent(),
                    p.getStatusSummary()
            ));
        }
        sb.append("\nGuidance: ").append(getPriorityGuidance()).append("\n");
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Pillar Actions Called by UI & Controllers
    // -------------------------------------------------------------------------

    public void saveTodayPrayers(boolean[] states) throws InvalidDataException {
        salahPillar.saveTodayPrayers(states);
        saveState();
    }

    public void saveTodayPrayers(boolean[] states, boolean inCongregation, boolean onTime, String note)
            throws InvalidDataException {
        salahPillar.saveTodayPrayers(states, inCongregation, onTime, note);
        saveState();
    }

    public void logPrayers(int count) throws InvalidDataException {
        salahPillar.logPrayers(count);
        saveState();
    }

    public void logPrayers(int count, boolean inCongregation, boolean onTime, String note)
            throws InvalidDataException {
        salahPillar.logPrayers(count, inCongregation, onTime, note);
        saveState();
    }

    public void logFitnessSession(double sessions) throws InvalidDataException {
        fitnessPillar.logWorkoutSession(sessions);
        saveState();
    }

    public FitnessPillar.WorkoutSession logDetailedFitnessSession(
            FitnessPillar.WorkoutCategory category,
            FitnessPillar.IntensityLevel intensity,
            int durationMinutes,
            double rpe,
            String notes,
            List<FitnessPillar.ExerciseEntry> exercises,
            double progressIncrement
    ) throws InvalidDataException {
        FitnessPillar.WorkoutSession session = fitnessPillar.logDetailedSession(
                category, intensity, durationMinutes, rpe, notes, exercises, progressIncrement
        );
        saveState();
        return session;
    }

    public void updateBodyMetrics(double heightCm, double weightKg) throws InvalidDataException {
        fitnessPillar.updateBodyMetrics(heightCm, weightKg);
        saveState();
    }

    public void updateBodyMetrics(double heightCm, double weightKg, double targetWeightKg, String note)
            throws InvalidDataException {
        fitnessPillar.updateBodyMetrics(heightCm, weightKg, targetWeightKg, note);
        saveState();
    }

    public void logStudySession(double hours, String topic) throws InvalidDataException {
        studyPillar.logStudySession(hours, topic);
        saveState();
    }

    public StudyPillar.StudySessionEntry logDetailedStudySession(
            double hours,
            String topic,
            StudyPillar.FocusQuality quality,
            int focusBlocks,
            String notes
    ) throws InvalidDataException {
        StudyPillar.StudySessionEntry entry = studyPillar.logDetailedStudySession(
                hours, topic, quality, focusBlocks, notes
        );
        saveState();
        return entry;
    }

    public void logMindsetCheckIn(double habitsCompleted, int moodRating) throws InvalidDataException {
        mindsetPillar.logMindsetCheckIn(habitsCompleted, moodRating);
        saveState();
    }

    public MindsetPillar.MindsetCheckInEntry logDetailedMindsetCheckIn(
            double habitsCompleted,
            int moodRating,
            String reflectionNote
    ) throws InvalidDataException {
        MindsetPillar.MindsetCheckInEntry entry = mindsetPillar.logDetailedCheckIn(
                habitsCompleted, moodRating, reflectionNote
        );
        saveState();
        return entry;
    }

    public void updateTargets(
            double salahTarget,
            double fitnessTarget,
            double studyTarget,
            double mindsetTarget
    ) throws InvalidDataException {
        salahPillar.setTargetValue(salahTarget);
        fitnessPillar.setTargetValue(fitnessTarget);
        studyPillar.setTargetValue(studyTarget);
        mindsetPillar.setTargetValue(mindsetTarget);
        saveState();
    }

    // -------------------------------------------------------------------------
    // Weekly Cycle Finalization & Advancement
    // -------------------------------------------------------------------------

    public WeeklyRecord finalizeWeekAndStartNext() throws WeeklyCycleException, InvalidDataException {
        return finalizeWeekAndStartNext("Archived Week " + currentWeek);
    }

    public WeeklyRecord finalizeWeekAndStartNext(String archiveNote)
            throws WeeklyCycleException, InvalidDataException {
        if (currentWeek < MIN_WEEK_NUMBER || currentWeek > MAX_WEEK_NUMBER) {
            throw WeeklyCycleException.invalidWeekNumber(currentWeek, MIN_WEEK_NUMBER, MAX_WEEK_NUMBER);
        }
        if (finalizedWeeks.contains(currentWeek)) {
            throw WeeklyCycleException.alreadyFinalized(currentWeek);
        }
        for (WeeklyRecord existing : history) {
            if (existing.getWeekNumber() == currentWeek) {
                throw WeeklyCycleException.alreadyFinalized(currentWeek);
            }
        }

        if (currentWeek >= MAX_WEEK_NUMBER) {
            throw WeeklyCycleException.transitionConflict(
                    currentWeek,
                    currentWeek + 1,
                    "Maximum supported week number (" + MAX_WEEK_NUMBER + ") reached."
            );
        }

        WeeklyRecord record = WeeklyRecord.fromPillars(
                currentWeek,
                salahPillar,
                fitnessPillar,
                studyPillar,
                mindsetPillar,
                archiveNote
        );

        storageManager.appendWeeklyRecord(record);

        history.add(record);
        history.sort(null);
        if (!finalizedWeeks.contains(currentWeek)) {
            finalizedWeeks.add(currentWeek);
            Collections.sort(finalizedWeeks);
        }

        salahPillar.resetWeeklyProgress();
        fitnessPillar.resetWeeklyProgress();
        studyPillar.resetWeeklyProgress();
        mindsetPillar.resetWeeklyProgress();

        this.currentWeek = currentWeek + 1;
        saveState();
        return record;
    }

    // -------------------------------------------------------------------------
    // History Analytics & Helpers
    // -------------------------------------------------------------------------

    public double getAverageArchivedScore() {
        if (history.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        for (WeeklyRecord r : history) {
            sum += r.getTotalScore();
        }
        return Math.round((sum / history.size()) * 10.0) / 10.0;
    }

    public WeeklyRecord getBestArchivedRecord() {
        WeeklyRecord best = null;
        for (WeeklyRecord r : history) {
            if (best == null || r.getTotalScore() > best.getTotalScore()) {
                best = r;
            }
        }
        return best;
    }

    public WeeklyRecord getLatestArchivedRecord() {
        if (history.isEmpty()) {
            return null;
        }
        return history.get(history.size() - 1);
    }

    private static int clampWeek(int week) {
        if (week < MIN_WEEK_NUMBER) return MIN_WEEK_NUMBER;
        if (week > MAX_WEEK_NUMBER) return MAX_WEEK_NUMBER;
        return week;
    }

    @Override
    public String toString() {
        return "PrimeSelfService{" +
                "currentWeek=" + currentWeek +
                ", totalScore=" + getTotalScoreOutOf100() +
                ", rank='" + getOverallRank() + '\'' +
                ", archivedWeeks=" + history.size() +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PrimeSelfService that)) return false;
        return currentWeek == that.currentWeek
                && Objects.equals(salahPillar, that.salahPillar)
                && Objects.equals(fitnessPillar, that.fitnessPillar)
                && Objects.equals(studyPillar, that.studyPillar)
                && Objects.equals(mindsetPillar, that.mindsetPillar);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currentWeek, salahPillar, fitnessPillar, studyPillar, mindsetPillar);
    }
}
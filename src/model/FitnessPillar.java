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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Physical discipline and body-composition pillar for {@code PrimeSelf}.
 *
 * <p>Extends {@link Pillar} while preserving existing constructors, body metric
 * validation bounds, progress/streak behavior, and {@code FITNESS|target|current|streak|height|weight}
 * storage compatibility. Adds workout session logs, exercise performance tracking,
 * personal records (PRs), reusable workout templates, target weight and delta
 * calculations, daily water/step counters, body measurements, readiness analysis,
 * and report/CSV formatting.</p>
 */
public class FitnessPillar extends Pillar {

    public static final double MIN_HEIGHT_CM = 50.0;
    public static final double MAX_HEIGHT_CM = 260.0;
    public static final double MIN_WEIGHT_KG = 15.0;
    public static final double MAX_WEIGHT_KG = 350.0;
    public static final double DEFAULT_TARGET_WEIGHT_KG = 80.0;
    public static final int DEFAULT_DAILY_WATER_TARGET_ML = 2500;
    public static final int DEFAULT_DAILY_STEPS_TARGET = 8000;
    public static final int DEFAULT_WEEKLY_MINUTES_TARGET = 150;

    public static final int MAX_SESSIONS_STORED = 250;
    public static final int MAX_WEIGHT_HISTORY_STORED = 150;
    public static final int MAX_MEASUREMENT_HISTORY_STORED = 100;
    public static final int MAX_TEMPLATES_STORED = 40;

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ISO_LOCAL_DATE;

    // -------------------------------------------------------------------------
    // Enums & Nested Domain Types
    // -------------------------------------------------------------------------

    public enum WorkoutCategory {
        STRENGTH("Strength Training", 1.15, 6.0, "Resistance & hypertrophy work"),
        CARDIO("Cardio / Conditioning", 1.10, 7.5, "Aerobic endurance & heart health"),
        WALKING("Brisk Walking / Rucking", 1.00, 4.2, "Low-impact daily movement & fat burn"),
        MOBILITY("Mobility / Stretching / Yoga", 0.90, 2.8, "Joint range, flexibility & recovery"),
        SPORT("Sports / Recreation", 1.10, 7.0, "Field/court play & agility"),
        HIIT("HIIT / Circuit", 1.20, 9.0, "High-intensity intervals & conditioning");

        private final String displayName;
        private final double qualityMultiplier;
        private final double baseMet;
        private final String description;

        WorkoutCategory(String displayName, double qualityMultiplier, double baseMet, String description) {
            this.displayName = displayName;
            this.qualityMultiplier = qualityMultiplier;
            this.baseMet = baseMet;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public double getQualityMultiplier() {
            return qualityMultiplier;
        }

        public double getBaseMet() {
            return baseMet;
        }

        public String getDescription() {
            return description;
        }

        public static WorkoutCategory fromString(String raw) {
            if (raw == null || raw.isBlank()) {
                return STRENGTH;
            }
            String normalized = raw.trim().toUpperCase(Locale.ROOT);
            for (WorkoutCategory cat : values()) {
                if (cat.name().equals(normalized) || cat.displayName.equalsIgnoreCase(raw.trim())) {
                    return cat;
                }
            }
            if (normalized.contains("STRENGTH") || normalized.contains("LIFT") || normalized.contains("GYM")) {
                return STRENGTH;
            }
            if (normalized.contains("CARDIO") || normalized.contains("RUN") || normalized.contains("CYCLE")) {
                return CARDIO;
            }
            if (normalized.contains("WALK") || normalized.contains("RUCK")) {
                return WALKING;
            }
            if (normalized.contains("MOBIL") || normalized.contains("YOGA") || normalized.contains("STRETCH")) {
                return MOBILITY;
            }
            if (normalized.contains("SPORT") || normalized.contains("FOOTBALL") || normalized.contains("BASKETBALL")) {
                return SPORT;
            }
            if (normalized.contains("HIIT") || normalized.contains("CIRCUIT")) {
                return HIIT;
            }
            return STRENGTH;
        }
    }

    public enum IntensityLevel {
        LOW("Low", 0.80, 5.0, "Light effort, easy conversational breathing"),
        MODERATE("Moderate", 1.00, 7.0, "Steady challenge, controlled form"),
        HIGH("High", 1.15, 8.5, "Hard effort, 1-2 reps in reserve"),
        VIGOROUS("Vigorous / Max", 1.25, 9.5, "Near-maximal output, high strain");

        private final String label;
        private final double scoreWeight;
        private final double defaultRpe;
        private final String guidance;

        IntensityLevel(String label, double scoreWeight, double defaultRpe, String guidance) {
            this.label = label;
            this.scoreWeight = scoreWeight;
            this.defaultRpe = defaultRpe;
            this.guidance = guidance;
        }

        public String getLabel() {
            return label;
        }

        public double getScoreWeight() {
            return scoreWeight;
        }

        public double getDefaultRpe() {
            return defaultRpe;
        }

        public String getGuidance() {
            return guidance;
        }

        public static IntensityLevel fromString(String raw) {
            if (raw == null || raw.isBlank()) {
                return MODERATE;
            }
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            for (IntensityLevel level : values()) {
                if (level.name().equals(norm) || level.label.equalsIgnoreCase(raw.trim())) {
                    return level;
                }
            }
            if (norm.startsWith("L")) return LOW;
            if (norm.startsWith("H")) return HIGH;
            if (norm.startsWith("V") || norm.startsWith("M")) return VIGOROUS;
            return MODERATE;
        }
    }

    public enum ReadinessStatus {
        PEAK("Primed & Ready", "Low residual fatigue; ready for quality or progressive sessions."),
        GOOD("Good to Train", "Balanced workload; steady training or progressive overload."),
        MODERATE_FATIGUE("Moderate Fatigue", "Accumulated strain; favor clean technique, moderate effort, or mobility."),
        HIGH_FATIGUE("High Fatigue / Recovery Needed", "Elevated strain; consider active recovery, sleep, and deload.");

        private final String label;
        private final String recommendation;

        ReadinessStatus(String label, String recommendation) {
            this.label = label;
            this.recommendation = recommendation;
        }

        public String getLabel() {
            return label;
        }

        public String getRecommendation() {
            return recommendation;
        }
    }

    public static final class ExerciseEntry {
        private final String exerciseName;
        private final int sets;
        private final int reps;
        private final double weightKg;

        public ExerciseEntry(String exerciseName, int sets, int reps, double weightKg) {
            this.exerciseName = (exerciseName == null || exerciseName.isBlank())
                    ? "General Movement"
                    : exerciseName.trim().replace(",", " ").replace(";", " ").replace("~", "-").replace("|", "/");
            this.sets = Math.max(1, sets);
            this.reps = Math.max(1, reps);
            this.weightKg = Math.max(0.0, round1(weightKg));
        }

        public String getExerciseName() {
            return exerciseName;
        }

        public int getSets() {
            return sets;
        }

        public int getReps() {
            return reps;
        }

        public double getWeightKg() {
            return weightKg;
        }

        public double getTotalVolumeKg() {
            return round1(sets * reps * weightKg);
        }

        public String toCompactText() {
            if (weightKg > 0.0) {
                return String.format(Locale.ROOT, "%s: %dx%d @ %.1f kg", exerciseName, sets, reps, weightKg);
            }
            return String.format(Locale.ROOT, "%s: %dx%d", exerciseName, sets, reps);
        }

        public String serialize() {
            return String.join(
                    "~",
                    escapeField(exerciseName),
                    Integer.toString(sets),
                    Integer.toString(reps),
                    Double.toString(weightKg)
            );
        }

        public static ExerciseEntry deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 4) {
                return null;
            }
            try {
                String name = unescapeField(p[0]);
                int s = Integer.parseInt(p[1].trim());
                int r = Integer.parseInt(p[2].trim());
                double w = Double.parseDouble(p[3].trim());
                return new ExerciseEntry(name, s, r, w);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static final class WorkoutSession {
        private final String id;
        private final LocalDateTime timestamp;
        private final WorkoutCategory category;
        private final IntensityLevel intensity;
        private final int durationMinutes;
        private final double rpe;
        private final int estimatedCalories;
        private final String notes;
        private final List<ExerciseEntry> exercises;

        public WorkoutSession(
                WorkoutCategory category,
                IntensityLevel intensity,
                int durationMinutes,
                double rpe,
                int estimatedCalories,
                String notes
        ) {
            this(
                    UUID.randomUUID().toString().substring(0, 8),
                    LocalDateTime.now(),
                    category,
                    intensity,
                    durationMinutes,
                    rpe,
                    estimatedCalories,
                    notes,
                    Collections.emptyList()
            );
        }

        public WorkoutSession(
                String id,
                LocalDateTime timestamp,
                WorkoutCategory category,
                IntensityLevel intensity,
                int durationMinutes,
                double rpe,
                int estimatedCalories,
                String notes,
                List<ExerciseEntry> exercises
        ) {
            this.id = (id == null || id.isBlank()) ? UUID.randomUUID().toString().substring(0, 8) : id.trim();
            this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
            this.category = category != null ? category : WorkoutCategory.STRENGTH;
            this.intensity = intensity != null ? intensity : IntensityLevel.MODERATE;
            this.durationMinutes = Math.max(1, durationMinutes);
            this.rpe = clamp(rpe, 1.0, 10.0);
            this.estimatedCalories = Math.max(0, estimatedCalories);
            this.notes = notes == null ? "" : notes.trim().replace("|", "/").replace("\n", " ");
            this.exercises = exercises == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(exercises));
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

        public WorkoutCategory getCategory() {
            return category;
        }

        public IntensityLevel getIntensity() {
            return intensity;
        }

        public int getDurationMinutes() {
            return durationMinutes;
        }

        public double getRpe() {
            return rpe;
        }

        public int getEstimatedCalories() {
            return estimatedCalories;
        }

        public String getNotes() {
            return notes;
        }

        public List<ExerciseEntry> getExercises() {
            return exercises;
        }

        public double getSessionTotalVolumeKg() {
            double total = 0.0;
            for (ExerciseEntry ex : exercises) {
                total += ex.getTotalVolumeKg();
            }
            return round1(total);
        }

        public double getTrainingLoad() {
            return round1(durationMinutes * intensity.getScoreWeight() * (rpe / 7.0));
        }

        public String toCompactSummary() {
            String notePart = notes.isEmpty() ? "" : " - " + notes;
            String exPart = exercises.isEmpty() ? "" : " [" + exercises.size() + " ex]";
            return String.format(
                    Locale.ROOT,
                    "[%s] %s (%d min, %s, RPE %.1f, ~%d kcal)%s%s",
                    getDate(),
                    category.getDisplayName(),
                    durationMinutes,
                    intensity.getLabel(),
                    rpe,
                    estimatedCalories,
                    exPart,
                    notePart
            );
        }

        public String serialize() {
            String exSerialized = exercises.stream()
                    .map(ExerciseEntry::serialize)
                    .collect(Collectors.joining(","));

            return String.join(
                    "~",
                    escapeField(id),
                    timestamp.format(TIMESTAMP_FORMATTER),
                    category.name(),
                    intensity.name(),
                    Integer.toString(durationMinutes),
                    Double.toString(rpe),
                    Integer.toString(estimatedCalories),
                    escapeField(notes),
                    escapeField(exSerialized)
            );
        }

        public static WorkoutSession deserialize(String line) {
            if (line == null || line.isBlank()) {
                return null;
            }
            String[] parts = line.split("~", -1);
            if (parts.length < 7) {
                return null;
            }
            try {
                String id = unescapeField(parts[0]);
                LocalDateTime ts = LocalDateTime.parse(parts[1], TIMESTAMP_FORMATTER);
                WorkoutCategory cat = WorkoutCategory.fromString(parts[2]);
                IntensityLevel inten = IntensityLevel.fromString(parts[3]);
                int mins = Integer.parseInt(parts[4].trim());
                double rpe = Double.parseDouble(parts[5].trim());
                int kcal = Integer.parseInt(parts[6].trim());
                String notes = parts.length >= 8 ? unescapeField(parts[7]) : "";
                List<ExerciseEntry> parsedExercises = new ArrayList<>();
                if (parts.length >= 9 && !parts[8].isBlank()) {
                    for (String exToken : unescapeField(parts[8]).split(",")) {
                        ExerciseEntry entry = ExerciseEntry.deserialize(exToken);
                        if (entry != null) {
                            parsedExercises.add(entry);
                        }
                    }
                }
                return new WorkoutSession(id, ts, cat, inten, mins, rpe, kcal, notes, parsedExercises);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static final class WeightLogEntry {
        private final LocalDate date;
        private final double weightKg;
        private final String note;

        public WeightLogEntry(LocalDate date, double weightKg, String note) {
            this.date = date != null ? date : LocalDate.now();
            this.weightKg = sanitizeWeightOrDefault(weightKg, DEFAULT_TARGET_WEIGHT_KG);
            this.note = note == null ? "" : note.trim().replace("~", "-").replace("|", "/");
        }

        public LocalDate getDate() {
            return date;
        }

        public double getWeightKg() {
            return weightKg;
        }

        public String getNote() {
            return note;
        }

        public String serialize() {
            return date.format(DATE_FORMATTER) + "~" + weightKg + "~" + escapeField(note);
        }

        public static WeightLogEntry deserialize(String line) {
            if (line == null || line.isBlank()) {
                return null;
            }
            String[] parts = line.split("~", -1);
            if (parts.length < 2) {
                return null;
            }
            try {
                LocalDate d = LocalDate.parse(parts[0].trim(), DATE_FORMATTER);
                double w = Double.parseDouble(parts[1].trim());
                String n = parts.length >= 3 ? unescapeField(parts[2]) : "";
                return new WeightLogEntry(d, w, n);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static final class BodyMeasurementEntry {
        private final LocalDate date;
        private final double waistCm;
        private final double chestCm;
        private final double hipsCm;
        private final double armCm;
        private final double bodyFatPercent;
        private final String note;

        public BodyMeasurementEntry(
                LocalDate date,
                double waistCm,
                double chestCm,
                double hipsCm,
                double armCm,
                double bodyFatPercent,
                String note
        ) {
            this.date = date != null ? date : LocalDate.now();
            this.waistCm = Math.max(0.0, round1(waistCm));
            this.chestCm = Math.max(0.0, round1(chestCm));
            this.hipsCm = Math.max(0.0, round1(hipsCm));
            this.armCm = Math.max(0.0, round1(armCm));
            this.bodyFatPercent = clamp(round1(bodyFatPercent), 0.0, 70.0);
            this.note = note == null ? "" : note.trim().replace("~", "-").replace("|", "/");
        }

        public LocalDate getDate() {
            return date;
        }

        public double getWaistCm() {
            return waistCm;
        }

        public double getChestCm() {
            return chestCm;
        }

        public double getHipsCm() {
            return hipsCm;
        }

        public double getArmCm() {
            return armCm;
        }

        public double getBodyFatPercent() {
            return bodyFatPercent;
        }

        public String getNote() {
            return note;
        }

        public double getWaistToHipRatio() {
            if (hipsCm <= 0.0) return 0.0;
            return Math.round((waistCm / hipsCm) * 100.0) / 100.0;
        }

        public String serialize() {
            return String.join(
                    "~",
                    date.format(DATE_FORMATTER),
                    Double.toString(waistCm),
                    Double.toString(chestCm),
                    Double.toString(hipsCm),
                    Double.toString(armCm),
                    Double.toString(bodyFatPercent),
                    escapeField(note)
            );
        }

        public static BodyMeasurementEntry deserialize(String line) {
            if (line == null || line.isBlank()) {
                return null;
            }
            String[] p = line.split("~", -1);
            if (p.length < 6) {
                return null;
            }
            try {
                LocalDate d = LocalDate.parse(p[0].trim(), DATE_FORMATTER);
                double waist = Double.parseDouble(p[1].trim());
                double chest = Double.parseDouble(p[2].trim());
                double hips = Double.parseDouble(p[3].trim());
                double arm = Double.parseDouble(p[4].trim());
                double bf = Double.parseDouble(p[5].trim());
                String n = p.length >= 7 ? unescapeField(p[6]) : "";
                return new BodyMeasurementEntry(d, waist, chest, hips, arm, bf, n);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static final class WorkoutTemplate {
        private final String templateId;
        private final String name;
        private final WorkoutCategory category;
        private final IntensityLevel intensity;
        private final int defaultDurationMinutes;
        private final double defaultRpe;
        private final String defaultNotes;
        private final List<ExerciseEntry> defaultExercises;

        public WorkoutTemplate(
                String name,
                WorkoutCategory category,
                IntensityLevel intensity,
                int defaultDurationMinutes,
                double defaultRpe,
                String defaultNotes,
                List<ExerciseEntry> defaultExercises
        ) {
            this(
                    UUID.randomUUID().toString().substring(0, 8),
                    name,
                    category,
                    intensity,
                    defaultDurationMinutes,
                    defaultRpe,
                    defaultNotes,
                    defaultExercises
            );
        }

        public WorkoutTemplate(
                String templateId,
                String name,
                WorkoutCategory category,
                IntensityLevel intensity,
                int defaultDurationMinutes,
                double defaultRpe,
                String defaultNotes,
                List<ExerciseEntry> defaultExercises
        ) {
            this.templateId = (templateId == null || templateId.isBlank())
                    ? UUID.randomUUID().toString().substring(0, 8)
                    : templateId.trim();
            this.name = (name == null || name.isBlank())
                    ? "Custom Routine"
                    : name.trim().replace("~", "-").replace("|", "/").replace(";", ",");
            this.category = category != null ? category : WorkoutCategory.STRENGTH;
            this.intensity = intensity != null ? intensity : IntensityLevel.MODERATE;
            this.defaultDurationMinutes = Math.max(5, defaultDurationMinutes);
            this.defaultRpe = clamp(defaultRpe, 1.0, 10.0);
            this.defaultNotes = defaultNotes == null ? "" : defaultNotes.trim();
            this.defaultExercises = defaultExercises == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(defaultExercises));
        }

        public String getTemplateId() {
            return templateId;
        }

        public String getName() {
            return name;
        }

        public WorkoutCategory getCategory() {
            return category;
        }

        public IntensityLevel getIntensity() {
            return intensity;
        }

        public int getDefaultDurationMinutes() {
            return defaultDurationMinutes;
        }

        public double getDefaultRpe() {
            return defaultRpe;
        }

        public String getDefaultNotes() {
            return defaultNotes;
        }

        public List<ExerciseEntry> getDefaultExercises() {
            return defaultExercises;
        }

        public String serialize() {
            String exString = defaultExercises.stream()
                    .map(ExerciseEntry::serialize)
                    .collect(Collectors.joining(","));
            return String.join(
                    "~",
                    escapeField(templateId),
                    escapeField(name),
                    category.name(),
                    intensity.name(),
                    Integer.toString(defaultDurationMinutes),
                    Double.toString(defaultRpe),
                    escapeField(defaultNotes),
                    escapeField(exString)
            );
        }

        public static WorkoutTemplate deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 7) {
                return null;
            }
            try {
                String id = unescapeField(p[0]);
                String n = unescapeField(p[1]);
                WorkoutCategory cat = WorkoutCategory.fromString(p[2]);
                IntensityLevel inten = IntensityLevel.fromString(p[3]);
                int mins = Integer.parseInt(p[4].trim());
                double rpe = Double.parseDouble(p[5].trim());
                String notes = unescapeField(p[6]);
                List<ExerciseEntry> exList = new ArrayList<>();
                if (p.length >= 8 && !p[7].isBlank()) {
                    for (String token : unescapeField(p[7]).split(",")) {
                        ExerciseEntry ex = ExerciseEntry.deserialize(token);
                        if (ex != null) {
                            exList.add(ex);
                        }
                    }
                }
                return new WorkoutTemplate(id, n, cat, inten, mins, rpe, notes, exList);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static final class PersonalRecord {
        private final String exerciseName;
        private final double maxWeightKg;
        private final int repsAtMaxWeight;
        private final double estimatedOneRepMaxKg;
        private final LocalDate achievedDate;

        public PersonalRecord(
                String exerciseName,
                double maxWeightKg,
                int repsAtMaxWeight,
                double estimatedOneRepMaxKg,
                LocalDate achievedDate
        ) {
            this.exerciseName = exerciseName == null ? "Exercise" : exerciseName.trim();
            this.maxWeightKg = Math.max(0.0, round1(maxWeightKg));
            this.repsAtMaxWeight = Math.max(1, repsAtMaxWeight);
            this.estimatedOneRepMaxKg = Math.max(this.maxWeightKg, round1(estimatedOneRepMaxKg));
            this.achievedDate = achievedDate != null ? achievedDate : LocalDate.now();
        }

        public String getExerciseName() {
            return exerciseName;
        }

        public double getMaxWeightKg() {
            return maxWeightKg;
        }

        public int getRepsAtMaxWeight() {
            return repsAtMaxWeight;
        }

        public double getEstimatedOneRepMaxKg() {
            return estimatedOneRepMaxKg;
        }

        public LocalDate getAchievedDate() {
            return achievedDate;
        }

        public String serialize() {
            return String.join(
                    "~",
                    escapeField(exerciseName),
                    Double.toString(maxWeightKg),
                    Integer.toString(repsAtMaxWeight),
                    Double.toString(estimatedOneRepMaxKg),
                    achievedDate.format(DATE_FORMATTER)
            );
        }

        public static PersonalRecord deserialize(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] p = raw.split("~", -1);
            if (p.length < 5) {
                return null;
            }
            try {
                String name = unescapeField(p[0]);
                double maxW = Double.parseDouble(p[1].trim());
                int reps = Integer.parseInt(p[2].trim());
                double e1rm = Double.parseDouble(p[3].trim());
                LocalDate date = LocalDate.parse(p[4].trim(), DATE_FORMATTER);
                return new PersonalRecord(name, maxW, reps, e1rm, date);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Core & Extended Fitness State
    // -------------------------------------------------------------------------

    private double heightCm;
    private double weightKg;
    private double startingWeightKg;
    private double targetWeightKg;

    private int dailyWaterMl;
    private int dailyWaterTargetMl;
    private int dailySteps;
    private int dailyStepsTarget;
    private int weeklyActiveMinutesTarget;
    private String pillarNote;

    private final List<WorkoutSession> sessions = new ArrayList<>();
    private final List<WeightLogEntry> weightHistory = new ArrayList<>();
    private final List<BodyMeasurementEntry> measurementHistory = new ArrayList<>();
    private final List<WorkoutTemplate> workoutTemplates = new ArrayList<>();
    private final Map<String, PersonalRecord> personalRecords = new LinkedHashMap<>();

    private final EnumMap<WorkoutCategory, Integer> categoryCounts = new EnumMap<>(WorkoutCategory.class);
    private final EnumMap<WorkoutCategory, Integer> categoryMinutes = new EnumMap<>(WorkoutCategory.class);
    private final Map<LocalDate, Integer> dailyMinutesMap = new LinkedHashMap<>();

    // -------------------------------------------------------------------------
    // Constructor & Validation (Preserving Original Signature)
    // -------------------------------------------------------------------------

    public FitnessPillar(double weeklySessionTarget, double completedSessions, int streakDays,
                         double heightCm, double weightKg) throws InvalidDataException {
        super("FITNESS", "Fitness", "Body & Vitality", weeklySessionTarget, completedSessions, streakDays);
        validateBodyMetrics(heightCm, weightKg);
        this.heightCm = round1(heightCm);
        this.weightKg = round1(weightKg);
        this.startingWeightKg = this.weightKg;
        this.targetWeightKg = DEFAULT_TARGET_WEIGHT_KG;

        this.dailyWaterMl = 0;
        this.dailyWaterTargetMl = DEFAULT_DAILY_WATER_TARGET_ML;
        this.dailySteps = 0;
        this.dailyStepsTarget = DEFAULT_DAILY_STEPS_TARGET;
        this.weeklyActiveMinutesTarget = DEFAULT_WEEKLY_MINUTES_TARGET;
        this.pillarNote = "";

        initializeMaps();
        recordWeightSnapshot(LocalDate.now(), this.weightKg, "Initial baseline");
        installDefaultTemplatesIfEmpty();
    }

    private void validateBodyMetrics(double heightCm, double weightKg) throws InvalidDataException {
        if (Double.isNaN(heightCm) || Double.isInfinite(heightCm)
                || heightCm < MIN_HEIGHT_CM || heightCm > MAX_HEIGHT_CM) {
            throw InvalidDataException.outOfRange(
                    "Height",
                    heightCm,
                    MIN_HEIGHT_CM,
                    MAX_HEIGHT_CM,
                    "cm"
            );
        }
        if (Double.isNaN(weightKg) || Double.isInfinite(weightKg)
                || weightKg < MIN_WEIGHT_KG || weightKg > MAX_WEIGHT_KG) {
            throw InvalidDataException.outOfRange(
                    "Weight",
                    weightKg,
                    MIN_WEIGHT_KG,
                    MAX_WEIGHT_KG,
                    "kg"
            );
        }
    }

    private void initializeMaps() {
        for (WorkoutCategory category : WorkoutCategory.values()) {
            categoryCounts.put(category, 0);
            categoryMinutes.put(category, 0);
        }
    }

    public void installDefaultTemplatesIfEmpty() {
        if (!workoutTemplates.isEmpty()) {
            return;
        }
        workoutTemplates.add(new WorkoutTemplate(
                "tpl_strength_base",
                "Full Body Strength",
                WorkoutCategory.STRENGTH,
                IntensityLevel.MODERATE,
                45,
                7.5,
                "Compound lifts & core",
                List.of(
                        new ExerciseEntry("Squat", 3, 8, 60.0),
                        new ExerciseEntry("Bench Press", 3, 8, 50.0),
                        new ExerciseEntry("Row", 3, 10, 45.0)
                )
        ));
        workoutTemplates.add(new WorkoutTemplate(
                "tpl_brisk_walk",
                "Brisk Walk",
                WorkoutCategory.WALKING,
                IntensityLevel.MODERATE,
                40,
                6.0,
                "Steady outdoor or treadmill walk",
                Collections.emptyList()
        ));
        workoutTemplates.add(new WorkoutTemplate(
                "tpl_cardio_session",
                "Cardio Conditioning",
                WorkoutCategory.CARDIO,
                IntensityLevel.HIGH,
                30,
                8.0,
                "Aerobic endurance work",
                Collections.emptyList()
        ));
        workoutTemplates.add(new WorkoutTemplate(
                "tpl_mobility_reset",
                "Mobility & Stretch",
                WorkoutCategory.MOBILITY,
                IntensityLevel.LOW,
                20,
                5.0,
                "Recovery & joint range",
                Collections.emptyList()
        ));
    }

    // -------------------------------------------------------------------------
    // Body Metrics, Target Weight & BMI
    // -------------------------------------------------------------------------

    public double getHeightCm() {
        return heightCm;
    }

    public double getWeightKg() {
        return weightKg;
    }

    public double getStartingWeightKg() {
        return startingWeightKg;
    }

    public void setStartingWeightKg(double startingWeightKg) throws InvalidDataException {
        if (Double.isNaN(startingWeightKg) || Double.isInfinite(startingWeightKg)
                || startingWeightKg < MIN_WEIGHT_KG || startingWeightKg > MAX_WEIGHT_KG) {
            throw InvalidDataException.outOfRange(
                    "Starting weight",
                    startingWeightKg,
                    MIN_WEIGHT_KG,
                    MAX_WEIGHT_KG,
                    "kg"
            );
        }
        this.startingWeightKg = round1(startingWeightKg);
        touchUpdatedAt();
    }

    public double getTargetWeightKg() {
        return targetWeightKg;
    }

    public void setTargetWeightKg(double targetWeightKg) throws InvalidDataException {
        if (Double.isNaN(targetWeightKg) || Double.isInfinite(targetWeightKg)
                || targetWeightKg < MIN_WEIGHT_KG || targetWeightKg > MAX_WEIGHT_KG) {
            throw InvalidDataException.outOfRange(
                    "Target weight",
                    targetWeightKg,
                    MIN_WEIGHT_KG,
                    MAX_WEIGHT_KG,
                    "kg"
            );
        }
        this.targetWeightKg = round1(targetWeightKg);
        touchUpdatedAt();
    }

    public void updateBodyMetrics(double heightCm, double weightKg) throws InvalidDataException {
        validateBodyMetrics(heightCm, weightKg);
        this.heightCm = round1(heightCm);
        this.weightKg = round1(weightKg);
        recordWeightSnapshot(LocalDate.now(), this.weightKg, "Metrics updated");
        touchUpdatedAt();
    }

    public void updateBodyMetrics(double heightCm, double weightKg, double targetWeightKg, String note)
            throws InvalidDataException {
        validateBodyMetrics(heightCm, weightKg);
        if (Double.isNaN(targetWeightKg) || Double.isInfinite(targetWeightKg)
                || targetWeightKg < MIN_WEIGHT_KG || targetWeightKg > MAX_WEIGHT_KG) {
            throw InvalidDataException.outOfRange(
                    "Target weight",
                    targetWeightKg,
                    MIN_WEIGHT_KG,
                    MAX_WEIGHT_KG,
                    "kg"
            );
        }
        this.heightCm = round1(heightCm);
        this.weightKg = round1(weightKg);
        this.targetWeightKg = round1(targetWeightKg);
        recordWeightSnapshot(LocalDate.now(), this.weightKg, note == null ? "Metrics updated" : note);
        touchUpdatedAt();
    }

    public void recordWeightSnapshot(LocalDate date, double weight, String note) {
        LocalDate d = date != null ? date : LocalDate.now();
        double w = sanitizeWeightOrDefault(weight, this.weightKg);
        weightHistory.add(new WeightLogEntry(d, w, note));
        while (weightHistory.size() > MAX_WEIGHT_HISTORY_STORED) {
            weightHistory.remove(0);
        }
    }

    public void recordBodyMeasurements(
            double waistCm,
            double chestCm,
            double hipsCm,
            double armCm,
            double bodyFatPercent,
            String note
    ) {
        BodyMeasurementEntry entry = new BodyMeasurementEntry(
                LocalDate.now(), waistCm, chestCm, hipsCm, armCm, bodyFatPercent, note
        );
        measurementHistory.add(entry);
        while (measurementHistory.size() > MAX_MEASUREMENT_HISTORY_STORED) {
            measurementHistory.remove(0);
        }
        touchUpdatedAt();
    }

    public BodyMeasurementEntry getLatestMeasurements() {
        if (measurementHistory.isEmpty()) {
            return null;
        }
        return measurementHistory.get(measurementHistory.size() - 1);
    }

    public double getRemainingWeightToTargetKg() {
        return round1(weightKg - targetWeightKg);
    }

    public double getWeightChangeFromStartKg() {
        return round1(weightKg - startingWeightKg);
    }

    public double getTargetWeightProgressPercent() {
        double span = Math.abs(targetWeightKg - startingWeightKg);
        if (span < 0.05) {
            return Math.abs(weightKg - targetWeightKg) < 0.25 ? 100.0 : 0.0;
        }
        double pct = targetWeightKg < startingWeightKg
                ? ((startingWeightKg - weightKg) / span) * 100.0
                : ((weightKg - startingWeightKg) / span) * 100.0;
        return clamp(round1(pct), 0.0, 100.0);
    }

    public double getMovingAverageWeightKg(int windowSize) {
        if (weightHistory.isEmpty()) {
            return weightKg;
        }
        int n = Math.max(1, Math.min(windowSize, weightHistory.size()));
        double sum = 0.0;
        for (int i = weightHistory.size() - n; i < weightHistory.size(); i++) {
            sum += weightHistory.get(i).getWeightKg();
        }
        return round1(sum / n);
    }

    public double estimateBodyFatPercentFromBmi(int ageYears) {
        double safeAge = clamp(ageYears, 14, 90);
        double bmi = calculateBmi();
        if (bmi <= 0.0) return 0.0;
        double est = (1.20 * bmi) + (0.23 * safeAge) - 16.2;
        return clamp(round1(est), 5.0, 55.0);
    }

    public double getEstimatedLeanMassKg() {
        BodyMeasurementEntry latest = getLatestMeasurements();
        double bfPercent = (latest != null && latest.getBodyFatPercent() > 0.0)
                ? latest.getBodyFatPercent()
                : estimateBodyFatPercentFromBmi(22);
        double fatMassKg = weightKg * (bfPercent / 100.0);
        return round1(Math.max(10.0, weightKg - fatMassKg));
    }

    public String getFormattedHeightFeetInches() {
        double totalInches = heightCm / 2.54;
        int feet = (int) (totalInches / 12);
        int inches = (int) Math.round(totalInches % 12);
        if (inches == 12) {
            feet += 1;
            inches = 0;
        }
        return feet + "'" + inches + "\"";
    }

    public double calculateBmi() {
        double heightMeters = heightCm / 100.0;
        double bmi = weightKg / (heightMeters * heightMeters);
        return Math.round(bmi * 10.0) / 10.0;
    }

    public double calculateTargetBmi() {
        double heightMeters = heightCm / 100.0;
        double bmi = targetWeightKg / (heightMeters * heightMeters);
        return Math.round(bmi * 10.0) / 10.0;
    }

    public String getBmiCategory() {
        double bmi = calculateBmi();
        if (bmi < 18.5) {
            return "Underweight";
        } else if (bmi < 25.0) {
            return "Normal Weight";
        } else if (bmi < 30.0) {
            return "Overweight";
        } else {
            return "Obese";
        }
    }

    public String getHealthyWeightRangeKg() {
        double h = heightCm / 100.0;
        double minKg = Math.round(18.5 * h * h * 10.0) / 10.0;
        double maxKg = Math.round(24.9 * h * h * 10.0) / 10.0;
        return String.format(Locale.ROOT, "%.1f - %.1f kg", minKg, maxKg);
    }

    // -------------------------------------------------------------------------
    // Workout Logging, Templates, PRs & Undo
    // -------------------------------------------------------------------------

    public void logWorkoutSession(double sessions) throws InvalidDataException {
        if (Double.isNaN(sessions) || Double.isInfinite(sessions) || sessions <= 0) {
            throw InvalidDataException.outOfRange("Workout sessions", sessions, 0.5, 10.0, "sessions");
        }
        logDetailedSession(
                WorkoutCategory.STRENGTH,
                IntensityLevel.MODERATE,
                (int) Math.round(35 * sessions),
                7.0,
                "Logged session",
                Collections.emptyList(),
                sessions
        );
    }

    public WorkoutSession logDetailedSession(
            WorkoutCategory category,
            IntensityLevel intensity,
            int durationMinutes,
            double rpe,
            String notes
    ) throws InvalidDataException {
        return logDetailedSession(category, intensity, durationMinutes, rpe, notes, Collections.emptyList(), 1.0);
    }

    public WorkoutSession logDetailedSession(
            WorkoutCategory category,
            IntensityLevel intensity,
            int durationMinutes,
            double rpe,
            String notes,
            List<ExerciseEntry> exercises,
            double progressIncrement
    ) throws InvalidDataException {
        if (durationMinutes <= 0 || durationMinutes > 600) {
            throw InvalidDataException.outOfRange("Workout duration", durationMinutes, 1, 600, "minutes");
        }
        if (Double.isNaN(progressIncrement) || Double.isInfinite(progressIncrement) || progressIncrement <= 0) {
            throw InvalidDataException.outOfRange("Session credit", progressIncrement, 0.1, 20.0, "sessions");
        }

        WorkoutCategory safeCat = category != null ? category : WorkoutCategory.STRENGTH;
        IntensityLevel safeInt = intensity != null ? intensity : IntensityLevel.MODERATE;
        double safeRpe = clamp(rpe, 1.0, 10.0);
        List<ExerciseEntry> safeExercises = exercises == null
                ? Collections.emptyList()
                : new ArrayList<>(exercises);

        int estCalories = estimateCalories(safeCat, safeInt, durationMinutes, this.weightKg);
        WorkoutSession session = new WorkoutSession(
                UUID.randomUUID().toString().substring(0, 8),
                LocalDateTime.now(),
                safeCat,
                safeInt,
                durationMinutes,
                safeRpe,
                estCalories,
                notes,
                safeExercises
        );

        addProgress(progressIncrement);
        incrementStreak();

        sessions.add(session);
        while (sessions.size() > MAX_SESSIONS_STORED) {
            sessions.remove(0);
        }

        categoryCounts.put(safeCat, categoryCounts.getOrDefault(safeCat, 0) + 1);
        categoryMinutes.put(safeCat, categoryMinutes.getOrDefault(safeCat, 0) + durationMinutes);

        LocalDate d = session.getDate();
        dailyMinutesMap.put(d, dailyMinutesMap.getOrDefault(d, 0) + durationMinutes);
        updatePersonalRecordsFromExercises(safeExercises, d);

        return session;
    }

    public WorkoutSession logSessionFromTemplate(String templateIdOrName) throws InvalidDataException {
        if (templateIdOrName == null || templateIdOrName.isBlank()) {
            throw InvalidDataException.nullOrBlank("templateIdOrName", "Template name or ID must not be blank.");
        }
        for (WorkoutTemplate tpl : workoutTemplates) {
            if (tpl.getTemplateId().equals(templateIdOrName.trim())
                    || tpl.getName().equalsIgnoreCase(templateIdOrName.trim())) {
                String note = tpl.getDefaultNotes().isEmpty()
                        ? "Template: " + tpl.getName()
                        : tpl.getName() + " — " + tpl.getDefaultNotes();
                return logDetailedSession(
                        tpl.getCategory(),
                        tpl.getIntensity(),
                        tpl.getDefaultDurationMinutes(),
                        tpl.getDefaultRpe(),
                        note,
                        tpl.getDefaultExercises(),
                        1.0
                );
            }
        }
        throw new InvalidDataException("Workout template not found: " + templateIdOrName);
    }

    public void addOrUpdateTemplate(WorkoutTemplate template) {
        if (template == null) return;
        workoutTemplates.removeIf(t -> t.getTemplateId().equals(template.getTemplateId()));
        workoutTemplates.add(template);
        while (workoutTemplates.size() > MAX_TEMPLATES_STORED) {
            workoutTemplates.remove(0);
        }
    }

    public boolean removeTemplateById(String templateId) {
        if (templateId == null || templateId.isBlank()) return false;
        return workoutTemplates.removeIf(t -> t.getTemplateId().equals(templateId.trim()));
    }

    public WorkoutSession undoLastSession() {
        if (sessions.isEmpty()) {
            return null;
        }
        WorkoutSession removed = sessions.remove(sessions.size() - 1);
        decrementAggregationsForSession(removed);

        try {
            setCurrentValue(Math.max(0.0, getCurrentValue() - 1.0));
            if (sessions.isEmpty() && getStreakDays() > 0) {
                setStreakDays(Math.max(0, getStreakDays() - 1));
            }
        } catch (InvalidDataException ignored) {
            // Safe fallback
        }
        return removed;
    }

    public boolean removeSessionById(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return false;
        for (int i = 0; i < sessions.size(); i++) {
            if (sessions.get(i).getId().equals(sessionId.trim())) {
                WorkoutSession removed = sessions.remove(i);
                decrementAggregationsForSession(removed);
                try {
                    setCurrentValue(Math.max(0.0, getCurrentValue() - 1.0));
                } catch (InvalidDataException ignored) {
                    // Safe fallback
                }
                return true;
            }
        }
        return false;
    }

    private void decrementAggregationsForSession(WorkoutSession removed) {
        WorkoutCategory cat = removed.getCategory();
        categoryCounts.put(cat, Math.max(0, categoryCounts.getOrDefault(cat, 0) - 1));
        categoryMinutes.put(cat, Math.max(0, categoryMinutes.getOrDefault(cat, 0) - removed.getDurationMinutes()));

        LocalDate d = removed.getDate();
        int updatedMins = Math.max(0, dailyMinutesMap.getOrDefault(d, 0) - removed.getDurationMinutes());
        if (updatedMins == 0) {
            dailyMinutesMap.remove(d);
        } else {
            dailyMinutesMap.put(d, updatedMins);
        }
    }

    private void updatePersonalRecordsFromExercises(List<ExerciseEntry> exercises, LocalDate date) {
        if (exercises == null || exercises.isEmpty()) return;
        for (ExerciseEntry ex : exercises) {
            if (ex.getWeightKg() <= 0.0) continue;
            String key = ex.getExerciseName().toLowerCase(Locale.ROOT);
            double epley1Rm = round1(ex.getWeightKg() * (1.0 + (ex.getReps() / 30.0)));
            PersonalRecord prev = personalRecords.get(key);
            if (prev == null
                    || ex.getWeightKg() > prev.getMaxWeightKg()
                    || epley1Rm > prev.getEstimatedOneRepMaxKg()) {
                personalRecords.put(key, new PersonalRecord(
                        ex.getExerciseName(),
                        Math.max(ex.getWeightKg(), prev != null ? prev.getMaxWeightKg() : 0.0),
                        ex.getReps(),
                        Math.max(epley1Rm, prev != null ? prev.getEstimatedOneRepMaxKg() : 0.0),
                        date
                ));
            }
        }
    }

    public static int estimateCalories(
            WorkoutCategory category,
            IntensityLevel intensity,
            int durationMinutes,
            double weightKg
    ) {
        WorkoutCategory cat = category != null ? category : WorkoutCategory.STRENGTH;
        IntensityLevel inten = intensity != null ? intensity : IntensityLevel.MODERATE;
        int mins = Math.max(1, durationMinutes);
        double w = Math.max(25.0, weightKg);
        double adjustedMet = cat.getBaseMet() * inten.getScoreWeight();
        return (int) Math.round(adjustedMet * w * (mins / 60.0));
    }

    // -------------------------------------------------------------------------
    // Daily Water & Steps Counters
    // -------------------------------------------------------------------------

    public void addWaterMl(int ml) {
        if (ml <= 0) return;
        this.dailyWaterMl = Math.min(10000, this.dailyWaterMl + ml);
        touchUpdatedAt();
    }

    public void resetDailyWater() {
        this.dailyWaterMl = 0;
        touchUpdatedAt();
    }

    public int getDailyWaterMl() {
        return dailyWaterMl;
    }

    public void setDailyWaterMl(int dailyWaterMl) {
        this.dailyWaterMl = Math.max(0, Math.min(10000, dailyWaterMl));
        touchUpdatedAt();
    }

    public int getDailyWaterTargetMl() {
        return dailyWaterTargetMl;
    }

    public void setDailyWaterTargetMl(int dailyWaterTargetMl) {
        this.dailyWaterTargetMl = Math.max(500, dailyWaterTargetMl);
        touchUpdatedAt();
    }

    public double getWaterCompletionRatio() {
        if (dailyWaterTargetMl <= 0) return 0.0;
        return clamp((double) dailyWaterMl / dailyWaterTargetMl, 0.0, 1.0);
    }

    public void addSteps(int steps) {
        if (steps <= 0) return;
        this.dailySteps = Math.min(100000, this.dailySteps + steps);
        touchUpdatedAt();
    }

    public void setDailySteps(int steps) {
        this.dailySteps = Math.max(0, Math.min(100000, steps));
        touchUpdatedAt();
    }

    public int getDailySteps() {
        return dailySteps;
    }

    public int getDailyStepsTarget() {
        return dailyStepsTarget;
    }

    public void setDailyStepsTarget(int dailyStepsTarget) {
        this.dailyStepsTarget = Math.max(1000, dailyStepsTarget);
        touchUpdatedAt();
    }

    public double getStepsCompletionRatio() {
        if (dailyStepsTarget <= 0) return 0.0;
        return clamp((double) dailySteps / dailyStepsTarget, 0.0, 1.0);
    }

    public int getWeeklyActiveMinutesTarget() {
        return weeklyActiveMinutesTarget;
    }

    public void setWeeklyActiveMinutesTarget(int weeklyActiveMinutesTarget) {
        this.weeklyActiveMinutesTarget = Math.max(15, weeklyActiveMinutesTarget);
        touchUpdatedAt();
    }

    public String getPillarNote() {
        return pillarNote;
    }

    public void setPillarNote(String pillarNote) {
        this.pillarNote = pillarNote == null ? "" : pillarNote.trim().replace("|", "/");
        touchUpdatedAt();
    }

    // -------------------------------------------------------------------------
    // Analytics, Readiness & Summaries
    // -------------------------------------------------------------------------

    public int getTotalLoggedMinutes() {
        int sum = 0;
        for (WorkoutSession s : sessions) {
            sum += s.getDurationMinutes();
        }
        if (sum == 0 && !categoryMinutes.isEmpty()) {
            for (int m : categoryMinutes.values()) {
                sum += m;
            }
        }
        return sum;
    }

    public int getTotalEstimatedCalories() {
        int total = 0;
        for (WorkoutSession s : sessions) {
            total += s.getEstimatedCalories();
        }
        return total;
    }

    public double getTotalLiftedVolumeKg() {
        double total = 0.0;
        for (WorkoutSession s : sessions) {
            total += s.getSessionTotalVolumeKg();
        }
        return round1(total);
    }

    public double getAverageRpe() {
        if (sessions.isEmpty()) return 0.0;
        double sum = 0.0;
        for (WorkoutSession s : sessions) {
            sum += s.getRpe();
        }
        return round1(sum / sessions.size());
    }

    public double getTotalTrainingLoad() {
        double total = 0.0;
        for (WorkoutSession s : sessions) {
            total += s.getTrainingLoad();
        }
        return round1(total);
    }

    public ReadinessStatus evaluateReadiness() {
        double avgRpe = getAverageRpe();
        int count = sessions.size();
        int mins = getTotalLoggedMinutes();

        if (count == 0) {
            return ReadinessStatus.PEAK;
        }
        if (avgRpe >= 8.8 || mins >= 360 || count >= 8) {
            return ReadinessStatus.HIGH_FATIGUE;
        }
        if (avgRpe >= 7.8 || mins >= 240 || count >= 6) {
            return ReadinessStatus.MODERATE_FATIGUE;
        }
        if (avgRpe <= 6.8 && count <= 4) {
            return ReadinessStatus.PEAK;
        }
        return ReadinessStatus.GOOD;
    }

    public WorkoutCategory getTopWorkoutCategory() {
        WorkoutCategory top = null;
        int maxMins = -1;
        for (Map.Entry<WorkoutCategory, Integer> entry : categoryMinutes.entrySet()) {
            if (entry.getValue() > maxMins) {
                maxMins = entry.getValue();
                top = entry.getKey();
            }
        }
        return maxMins > 0 ? top : null;
    }

    public int getDistinctActiveDays() {
        Set<LocalDate> days = sessions.stream()
                .map(WorkoutSession::getDate)
                .collect(Collectors.toSet());
        days.addAll(dailyMinutesMap.keySet());
        return days.size();
    }

    public Map<DayOfWeek, Integer> getMinutesByDayOfWeek() {
        Map<DayOfWeek, Integer> map = new TreeMap<>(Comparator.comparingInt(DayOfWeek::getValue));
        for (DayOfWeek dow : DayOfWeek.values()) {
            map.put(dow, 0);
        }
        for (WorkoutSession s : sessions) {
            DayOfWeek dow = s.getDate().getDayOfWeek();
            map.put(dow, map.get(dow) + s.getDurationMinutes());
        }
        return map;
    }

    @Override
    public String getUnitLabel() {
        return "sessions";
    }

    @Override
    public String getStatusSummary() {
        double delta = getRemainingWeightToTargetKg();
        String goalText = Math.abs(delta) < 0.1
                ? "At target"
                : (delta > 0
                        ? String.format(Locale.ROOT, "%.1f kg to target", delta)
                        : String.format(Locale.ROOT, "%.1f kg under target", Math.abs(delta)));

        return String.format(
                Locale.ROOT,
                "%.1f / %.1f sessions | BMI: %.1f (%s) | %.1f kg, %.0f cm | %s",
                getCurrentValue(),
                getTargetValue(),
                calculateBmi(),
                getBmiCategory(),
                weightKg,
                heightCm,
                goalText
        );
    }

    @Override
    public String getGuidance() {
        String category = getBmiCategory();
        String healthyRange = getHealthyWeightRangeKg();
        ReadinessStatus readiness = evaluateReadiness();

        String baseTip;
        switch (category) {
            case "Underweight":
                baseTip = "BMI is " + calculateBmi() + " (Underweight). Healthy range for your height: " + healthyRange
                        + ". Focus on progressive strength training, nutrient-dense meals, and a steady calorie surplus.";
                break;
            case "Normal Weight":
                baseTip = "BMI is " + calculateBmi() + " (Normal Weight). Healthy range: " + healthyRange
                        + ". Maintain balanced strength + cardio sessions, hydration, and 7-8 hours of sleep.";
                break;
            case "Overweight":
                baseTip = "BMI is " + calculateBmi() + " (Overweight). Target healthy range: " + healthyRange
                        + ". Pair daily brisk walking/cardio and resistance work with a modest calorie deficit.";
                break;
            default:
                baseTip = "BMI is " + calculateBmi() + " (Obese). Target healthy range: " + healthyRange
                        + ". Start with low-impact daily movement (walking, cycling, swimming) and structured nutrition.";
                break;
        }

        return baseTip + " Readiness: " + readiness.getLabel() + " — " + readiness.getRecommendation();
    }

    public String formatDetailedReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== FITNESS PILLAR DETAILED REPORT ===\n");
        sb.append(String.format(
                Locale.ROOT,
                "Sessions: %.1f / %.1f | Streak: %d d | Active Minutes: %d / %d | Est. Burn: %d kcal | Avg RPE: %.1f%n",
                getCurrentValue(),
                getTargetValue(),
                getStreakDays(),
                getTotalLoggedMinutes(),
                weeklyActiveMinutesTarget,
                getTotalEstimatedCalories(),
                getAverageRpe()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Weight: %.1f kg (Start: %.1f kg, Target: %.1f kg, Delta: %.1f kg, Progress: %.1f%%) | 5-Log Avg: %.1f kg%n",
                weightKg,
                startingWeightKg,
                targetWeightKg,
                getRemainingWeightToTargetKg(),
                getTargetWeightProgressPercent(),
                getMovingAverageWeightKg(5)
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Height: %.1f cm (%s) | BMI: %.1f (%s) | Healthy Range: %s | Est. Lean Mass: %.1f kg%n",
                heightCm,
                getFormattedHeightFeetInches(),
                calculateBmi(),
                getBmiCategory(),
                getHealthyWeightRangeKg(),
                getEstimatedLeanMassKg()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "Hydration: %d / %d ml | Steps: %d / %d | Readiness: %s%n",
                dailyWaterMl,
                dailyWaterTargetMl,
                dailySteps,
                dailyStepsTarget,
                evaluateReadiness().getLabel()
        ));

        if (!pillarNote.isBlank()) {
            sb.append("Note: ").append(pillarNote).append("\n");
        }

        if (!personalRecords.isEmpty()) {
            sb.append("\nPersonal Records:\n");
            for (PersonalRecord pr : personalRecords.values()) {
                sb.append(String.format(
                        Locale.ROOT,
                        "  - %s: %.1f kg x %d (Est. 1RM %.1f kg, %s)%n",
                        pr.getExerciseName(),
                        pr.getMaxWeightKg(),
                        pr.getRepsAtMaxWeight(),
                        pr.getEstimatedOneRepMaxKg(),
                        pr.getAchievedDate()
                ));
            }
        }

        if (!sessions.isEmpty()) {
            sb.append("\nRecent Workout Sessions:\n");
            int start = Math.max(0, sessions.size() - 6);
            for (int i = sessions.size() - 1; i >= start; i--) {
                sb.append("  - ").append(sessions.get(i).toCompactSummary()).append("\n");
            }
        }
        return sb.toString();
    }

    public String exportSessionsCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("ID,Timestamp,Category,Intensity,Minutes,RPE,Calories,VolumeKg,Notes\n");
        for (WorkoutSession s : sessions) {
            sb.append(csvEscape(s.getId())).append(",")
                    .append(csvEscape(s.getTimestamp().format(TIMESTAMP_FORMATTER))).append(",")
                    .append(csvEscape(s.getCategory().getDisplayName())).append(",")
                    .append(csvEscape(s.getIntensity().getLabel())).append(",")
                    .append(s.getDurationMinutes()).append(",")
                    .append(s.getRpe()).append(",")
                    .append(s.getEstimatedCalories()).append(",")
                    .append(s.getSessionTotalVolumeKg()).append(",")
                    .append(csvEscape(s.getNotes())).append("\n");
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
                "FITNESS|%.2f|%.2f|%d|%.2f|%.2f",
                getTargetValue(),
                getCurrentValue(),
                getStreakDays(),
                heightCm,
                weightKg
        );
    }

    public String toExtendedStorageString() {
        String sessionPayload = sessions.stream()
                .map(WorkoutSession::serialize)
                .collect(Collectors.joining(";"));
        String weightPayload = weightHistory.stream()
                .map(WeightLogEntry::serialize)
                .collect(Collectors.joining(";"));
        String measurementPayload = measurementHistory.stream()
                .map(BodyMeasurementEntry::serialize)
                .collect(Collectors.joining(";"));
        String templatePayload = workoutTemplates.stream()
                .map(WorkoutTemplate::serialize)
                .collect(Collectors.joining(";"));
        String prPayload = personalRecords.values().stream()
                .map(PersonalRecord::serialize)
                .collect(Collectors.joining(";"));

        return String.join(
                "|",
                "FITNESS_EXT",
                format2(getTargetValue()),
                format2(getCurrentValue()),
                Integer.toString(getStreakDays()),
                format2(heightCm),
                format2(weightKg),
                format2(startingWeightKg),
                format2(targetWeightKg),
                Integer.toString(dailyWaterMl),
                Integer.toString(dailyWaterTargetMl),
                Integer.toString(dailySteps),
                Integer.toString(dailyStepsTarget),
                Integer.toString(weeklyActiveMinutesTarget),
                escapePipe(pillarNote),
                escapePipe(sessionPayload),
                escapePipe(weightPayload),
                escapePipe(measurementPayload),
                escapePipe(templatePayload),
                escapePipe(prPayload)
        );
    }

    public static FitnessPillar fromStorageString(String[] parts) throws InvalidDataException {
        if (parts == null || parts.length < 6) {
            throw InvalidDataException.corruptedStorage(
                    "FitnessPillar",
                    "Invalid FITNESS storage format; expected at least 6 fields.",
                    null
            );
        }
        try {
            double target = Double.parseDouble(parts[1].trim());
            double current = Double.parseDouble(parts[2].trim());
            int streak = Integer.parseInt(parts[3].trim());
            double height = Double.parseDouble(parts[4].trim());
            double weight = Double.parseDouble(parts[5].trim());
            return new FitnessPillar(target, current, streak, height, weight);
        } catch (NumberFormatException ex) {
            throw InvalidDataException.corruptedStorage(
                    "FitnessPillar",
                    "Failed to parse numeric fields in FITNESS storage record.",
                    ex
            );
        }
    }

    public static FitnessPillar fromExtendedStorageString(String serialized) throws InvalidDataException {
        if (serialized == null || serialized.isBlank()) {
            throw InvalidDataException.corruptedStorage("FitnessPillar", "Empty extended fitness record.", null);
        }
        String[] parts = serialized.split("\\|", -1);
        if (parts.length < 6) {
            throw InvalidDataException.corruptedStorage("FitnessPillar", "Insufficient fields in fitness record.", null);
        }

        int offset = "FITNESS_EXT".equalsIgnoreCase(parts[0].trim()) ? 1 : 0;
        if (parts.length < offset + 5) {
            throw InvalidDataException.corruptedStorage("FitnessPillar", "Missing core fitness fields.", null);
        }

        try {
            double target = Double.parseDouble(parts[offset].trim());
            double current = Double.parseDouble(parts[offset + 1].trim());
            int streak = Integer.parseInt(parts[offset + 2].trim());
            double height = Double.parseDouble(parts[offset + 3].trim());
            double weight = Double.parseDouble(parts[offset + 4].trim());

            FitnessPillar pillar = new FitnessPillar(target, current, streak, height, weight);

            if (parts.length > offset + 5) {
                pillar.startingWeightKg = sanitizeWeightOrDefault(
                        Double.parseDouble(parts[offset + 5].trim()), weight
                );
            }
            if (parts.length > offset + 6) {
                pillar.targetWeightKg = sanitizeWeightOrDefault(
                        Double.parseDouble(parts[offset + 6].trim()), DEFAULT_TARGET_WEIGHT_KG
                );
            }
            if (parts.length > offset + 7) {
                pillar.dailyWaterMl = Math.max(0, Integer.parseInt(parts[offset + 7].trim()));
            }
            if (parts.length > offset + 8) {
                pillar.dailyWaterTargetMl = Math.max(500, Integer.parseInt(parts[offset + 8].trim()));
            }
            if (parts.length > offset + 9) {
                pillar.dailySteps = Math.max(0, Integer.parseInt(parts[offset + 9].trim()));
            }
            if (parts.length > offset + 10) {
                pillar.dailyStepsTarget = Math.max(1000, Integer.parseInt(parts[offset + 10].trim()));
            }
            if (parts.length > offset + 11) {
                pillar.weeklyActiveMinutesTarget = Math.max(15, Integer.parseInt(parts[offset + 11].trim()));
            }
            if (parts.length > offset + 12) {
                pillar.pillarNote = unescapePipe(parts[offset + 12]);
            }

            if (parts.length > offset + 13 && !parts[offset + 13].isBlank()) {
                for (String token : unescapePipe(parts[offset + 13]).split(";")) {
                    WorkoutSession ws = WorkoutSession.deserialize(token);
                    if (ws != null) {
                        pillar.sessions.add(ws);
                        pillar.categoryCounts.put(
                                ws.getCategory(),
                                pillar.categoryCounts.getOrDefault(ws.getCategory(), 0) + 1
                        );
                        pillar.categoryMinutes.put(
                                ws.getCategory(),
                                pillar.categoryMinutes.getOrDefault(ws.getCategory(), 0) + ws.getDurationMinutes()
                        );
                        pillar.dailyMinutesMap.put(
                                ws.getDate(),
                                pillar.dailyMinutesMap.getOrDefault(ws.getDate(), 0) + ws.getDurationMinutes()
                        );
                    }
                }
            }

            if (parts.length > offset + 14 && !parts[offset + 14].isBlank()) {
                pillar.weightHistory.clear();
                for (String token : unescapePipe(parts[offset + 14]).split(";")) {
                    WeightLogEntry wl = WeightLogEntry.deserialize(token);
                    if (wl != null) {
                        pillar.weightHistory.add(wl);
                    }
                }
            }

            if (parts.length > offset + 15 && !parts[offset + 15].isBlank()) {
                for (String token : unescapePipe(parts[offset + 15]).split(";")) {
                    BodyMeasurementEntry bm = BodyMeasurementEntry.deserialize(token);
                    if (bm != null) {
                        pillar.measurementHistory.add(bm);
                    }
                }
            }

            if (parts.length > offset + 16 && !parts[offset + 16].isBlank()) {
                pillar.workoutTemplates.clear();
                for (String token : unescapePipe(parts[offset + 16]).split(";")) {
                    WorkoutTemplate wt = WorkoutTemplate.deserialize(token);
                    if (wt != null) {
                        pillar.workoutTemplates.add(wt);
                    }
                }
            }

            if (parts.length > offset + 17 && !parts[offset + 17].isBlank()) {
                for (String token : unescapePipe(parts[offset + 17]).split(";")) {
                    PersonalRecord pr = PersonalRecord.deserialize(token);
                    if (pr != null) {
                        pillar.personalRecords.put(pr.getExerciseName().toLowerCase(Locale.ROOT), pr);
                    }
                }
            }

            if (pillar.weightHistory.isEmpty()) {
                pillar.recordWeightSnapshot(LocalDate.now(), pillar.weightKg, "Restored baseline");
            }
            if (pillar.workoutTemplates.isEmpty()) {
                pillar.installDefaultTemplatesIfEmpty();
            }
            return pillar;
        } catch (InvalidDataException ex) {
            throw ex;
        } catch (Exception ex) {
            throw InvalidDataException.corruptedStorage("FitnessPillar", "Corrupted extended fitness record.", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Collection Accessors & Utility Helpers
    // -------------------------------------------------------------------------

    public List<WorkoutSession> getSessions() {
        return Collections.unmodifiableList(sessions);
    }

    public List<WeightLogEntry> getWeightHistory() {
        return Collections.unmodifiableList(weightHistory);
    }

    public List<BodyMeasurementEntry> getMeasurementHistory() {
        return Collections.unmodifiableList(measurementHistory);
    }

    public List<WorkoutTemplate> getWorkoutTemplates() {
        return Collections.unmodifiableList(workoutTemplates);
    }

    public Map<String, PersonalRecord> getPersonalRecords() {
        return Collections.unmodifiableMap(new HashMap<>(personalRecords));
    }

    public Map<WorkoutCategory, Integer> getCategoryCounts() {
        return Collections.unmodifiableMap(categoryCounts);
    }

    public Map<WorkoutCategory, Integer> getCategoryMinutes() {
        return Collections.unmodifiableMap(categoryMinutes);
    }

    public Map<LocalDate, Integer> getDailyMinutesMap() {
        Map<LocalDate, Integer> sorted = new LinkedHashMap<>();
        dailyMinutesMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private static double sanitizeWeightOrDefault(double val, double fallback) {
        if (Double.isNaN(val) || Double.isInfinite(val) || val < MIN_WEIGHT_KG || val > MAX_WEIGHT_KG) {
            return round1(fallback);
        }
        return round1(val);
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private static String format2(double val) {
        return String.format(Locale.ROOT, "%.2f", val);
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

    private static String csvEscape(String raw) {
        if (raw == null) return "\"\"";
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    @Override
    public String toString() {
        return "FitnessPillar{" +
                "current=" + getCurrentValue() +
                ", target=" + getTargetValue() +
                ", streak=" + getStreakDays() +
                ", heightCm=" + heightCm +
                ", weightKg=" + weightKg +
                ", targetWeightKg=" + targetWeightKg +
                ", bmi=" + calculateBmi() +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FitnessPillar that)) return false;
        return Double.compare(that.heightCm, heightCm) == 0
                && Double.compare(that.weightKg, weightKg) == 0
                && Double.compare(that.targetWeightKg, targetWeightKg) == 0
                && Double.compare(that.getCurrentValue(), getCurrentValue()) == 0
                && Double.compare(that.getTargetValue(), getTargetValue()) == 0
                && getStreakDays() == that.getStreakDays();
    }

    @Override
    public int hashCode() {
        return Objects.hash(heightCm, weightKg, targetWeightKg, getCurrentValue(), getTargetValue(), getStreakDays());
    }
}
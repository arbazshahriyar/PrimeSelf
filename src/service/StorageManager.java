package service;

import exception.InvalidDataException;
import exception.WeeklyCycleException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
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
import model.FitnessPillar;
import model.MindsetPillar;
import model.SalahPillar;
import model.StudyPillar;
import model.WeeklyRecord;

/**
 * File-backed persistence manager for {@code PrimeSelf} state and archived weekly cycles.
 *
 * <p>Stores active week/pillar state and historical {@link WeeklyRecord} snapshots in
 * plain UTF-8 text files under a configurable data directory (defaulting to
 * {@code ~/.primeself} or {@code ./primeself-data}), with atomic write-and-replace,
 * automatic backup fallback, and backward-compatible parsing for both core and extended
 * pillar records.</p>
 */
public class StorageManager {

    public static final String DEFAULT_DATA_DIR_NAME = ".primeself";
    public static final String STATE_FILE_NAME = "primeself_state.dat";
    public static final String HISTORY_FILE_NAME = "weekly_history.dat";
    public static final String BACKUP_SUFFIX = ".bak";
    public static final int DEFAULT_INITIAL_WEEK = 1;
    public static final int MIN_WEEK_NUMBER = 1;
    public static final int MAX_WEEK_NUMBER = 10_000;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /**
     * Immutable snapshot of the active application state loaded from or saved to disk.
     */
    public static final class ActiveStateSnapshot {
        private final int currentWeek;
        private final SalahPillar salahPillar;
        private final FitnessPillar fitnessPillar;
        private final StudyPillar studyPillar;
        private final MindsetPillar mindsetPillar;
        private final List<Integer> finalizedWeeks;
        private final Instant loadedOrSavedAt;

        public ActiveStateSnapshot(
                int currentWeek,
                SalahPillar salahPillar,
                FitnessPillar fitnessPillar,
                StudyPillar studyPillar,
                MindsetPillar mindsetPillar,
                List<Integer> finalizedWeeks
        ) {
            this.currentWeek = Math.max(MIN_WEEK_NUMBER, currentWeek);
            this.salahPillar = Objects.requireNonNull(salahPillar, "salahPillar must not be null");
            this.fitnessPillar = Objects.requireNonNull(fitnessPillar, "fitnessPillar must not be null");
            this.studyPillar = Objects.requireNonNull(studyPillar, "studyPillar must not be null");
            this.mindsetPillar = Objects.requireNonNull(mindsetPillar, "mindsetPillar must not be null");
            this.finalizedWeeks = finalizedWeeks == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(finalizedWeeks));
            this.loadedOrSavedAt = Instant.now();
        }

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

        public List<Integer> getFinalizedWeeks() {
            return finalizedWeeks;
        }

        public Instant getLoadedOrSavedAt() {
            return loadedOrSavedAt;
        }
    }

    /**
     * Diagnostic summary of storage directory and file health.
     */
    public static final class StorageHealthReport {
        private final Path dataDirectory;
        private final Path stateFile;
        private final Path historyFile;
        private final boolean directoryExists;
        private final boolean stateExists;
        private final boolean historyExists;
        private final long stateSizeBytes;
        private final long historySizeBytes;
        private final int archivedRecordCount;
        private final List<String> warnings;

        public StorageHealthReport(
                Path dataDirectory,
                Path stateFile,
                Path historyFile,
                boolean directoryExists,
                boolean stateExists,
                boolean historyExists,
                long stateSizeBytes,
                long historySizeBytes,
                int archivedRecordCount,
                List<String> warnings
        ) {
            this.dataDirectory = dataDirectory;
            this.stateFile = stateFile;
            this.historyFile = historyFile;
            this.directoryExists = directoryExists;
            this.stateExists = stateExists;
            this.historyExists = historyExists;
            this.stateSizeBytes = Math.max(0L, stateSizeBytes);
            this.historySizeBytes = Math.max(0L, historySizeBytes);
            this.archivedRecordCount = Math.max(0, archivedRecordCount);
            this.warnings = warnings == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(warnings));
        }

        public Path getDataDirectory() {
            return dataDirectory;
        }

        public Path getStateFile() {
            return stateFile;
        }

        public Path getHistoryFile() {
            return historyFile;
        }

        public boolean isDirectoryExists() {
            return directoryExists;
        }

        public boolean isStateExists() {
            return stateExists;
        }

        public boolean isHistoryExists() {
            return historyExists;
        }

        public long getStateSizeBytes() {
            return stateSizeBytes;
        }

        public long getHistorySizeBytes() {
            return historySizeBytes;
        }

        public int getArchivedRecordCount() {
            return archivedRecordCount;
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public String formatReport() {
            StringBuilder sb = new StringBuilder();
            sb.append("=== PRIMESELF STORAGE HEALTH REPORT ===\n");
            sb.append("Directory: ").append(dataDirectory.toAbsolutePath())
                    .append(" (exists=").append(directoryExists).append(")\n");
            sb.append("State File: ").append(stateFile.getFileName())
                    .append(" (exists=").append(stateExists)
                    .append(", size=").append(stateSizeBytes).append(" B)\n");
            sb.append("History File: ").append(historyFile.getFileName())
                    .append(" (exists=").append(historyExists)
                    .append(", size=").append(historySizeBytes)
                    .append(" B, records=").append(archivedRecordCount).append(")\n");
            if (!warnings.isEmpty()) {
                sb.append("Warnings:\n");
                for (String w : warnings) {
                    sb.append("  - ").append(w).append("\n");
                }
            } else {
                sb.append("Status: Healthy\n");
            }
            return sb.toString();
        }
    }

    private final Path dataDirectory;
    private final Path stateFilePath;
    private final Path historyFilePath;
    private final List<String> lastLoadWarnings = new ArrayList<>();

    public StorageManager() {
        this(resolveDefaultDataDirectory());
    }

    public StorageManager(String customDirectory) {
        this(customDirectory == null || customDirectory.isBlank()
                ? resolveDefaultDataDirectory()
                : Paths.get(customDirectory.trim()));
    }

    public StorageManager(Path dataDirectory) {
        this.dataDirectory = dataDirectory != null
                ? dataDirectory.toAbsolutePath().normalize()
                : resolveDefaultDataDirectory();
        this.stateFilePath = this.dataDirectory.resolve(STATE_FILE_NAME);
        this.historyFilePath = this.dataDirectory.resolve(HISTORY_FILE_NAME);
    }

    private static Path resolveDefaultDataDirectory() {
        String userHome = System.getProperty("user.home");
        if (userHome != null && !userHome.isBlank()) {
            return Paths.get(userHome.trim(), DEFAULT_DATA_DIR_NAME).toAbsolutePath().normalize();
        }
        return Paths.get("primeself-data").toAbsolutePath().normalize();
    }

    public Path getDataDirectory() {
        return dataDirectory;
    }

    public Path getStateFilePath() {
        return stateFilePath;
    }

    public Path getHistoryFilePath() {
        return historyFilePath;
    }

    public List<String> getLastLoadWarnings() {
        return Collections.unmodifiableList(lastLoadWarnings);
    }

    public void ensureStorageReady() throws InvalidDataException {
        try {
            if (!Files.exists(dataDirectory)) {
                Files.createDirectories(dataDirectory);
            } else if (!Files.isDirectory(dataDirectory)) {
                throw InvalidDataException.corruptedStorage(
                        dataDirectory.toString(),
                        "Storage path exists as a file rather than a directory.",
                        null
                );
            }
        } catch (InvalidDataException ex) {
            throw ex;
        } catch (IOException ex) {
            throw InvalidDataException.corruptedStorage(
                    dataDirectory.toString(),
                    "Unable to create or access PrimeSelf storage directory: " + ex.getMessage(),
                    ex
            );
        }
    }

    // -------------------------------------------------------------------------
    // Active State Save & Load
    // -------------------------------------------------------------------------

    public ActiveStateSnapshot createDefaultSnapshot() throws InvalidDataException {
        SalahPillar salah = new SalahPillar(35.0, 0.0, 0);
        FitnessPillar fitness = new FitnessPillar(4.0, 0.0, 0, 170.0, 75.0);
        StudyPillar study = new StudyPillar(15.0, 0.0, 0, StudyPillar.DEFAULT_FOCUS_TOPIC);
        MindsetPillar mindset = new MindsetPillar(14.0, 0.0, 0, MindsetPillar.DEFAULT_MOOD_RATING);
        return new ActiveStateSnapshot(
                DEFAULT_INITIAL_WEEK,
                salah,
                fitness,
                study,
                mindset,
                Collections.emptyList()
        );
    }

    public void saveActiveState(ActiveStateSnapshot snapshot) throws InvalidDataException {
        if (snapshot == null) {
            throw InvalidDataException.nullOrBlank("stateSnapshot", "Active state snapshot must not be null.");
        }
        ensureStorageReady();
        lastLoadWarnings.clear();

        List<String> lines = new ArrayList<>();
        lines.add("# PrimeSelf Active State File");
        lines.add("META|WEEK|" + snapshot.getCurrentWeek());
        lines.add("META|SAVED_AT|" + LocalDateTime.now().format(TIMESTAMP_FORMATTER));
        if (!snapshot.getFinalizedWeeks().isEmpty()) {
            String joinedWeeks = snapshot.getFinalizedWeeks().stream()
                    .distinct()
                    .sorted()
                    .map(String::valueOf)
                    .reduce((a, b) -> a + "," + b)
                    .orElse("");
            lines.add("META|FINALIZED_WEEKS|" + joinedWeeks);
        }
        lines.add(snapshot.getSalahPillar().toExtendedStorageString());
        lines.add(snapshot.getFitnessPillar().toExtendedStorageString());
        lines.add(snapshot.getStudyPillar().toExtendedStorageString());
        lines.add(snapshot.getMindsetPillar().toExtendedStorageString());

        writeLinesAtomically(stateFilePath, lines, "ActiveState");
    }

    public ActiveStateSnapshot loadActiveState() throws InvalidDataException {
        lastLoadWarnings.clear();
        ensureStorageReady();

        if (!Files.exists(stateFilePath)) {
            ActiveStateSnapshot defaults = createDefaultSnapshot();
            saveActiveState(defaults);
            return defaults;
        }

        List<String> lines = readLinesWithBackupFallback(stateFilePath, "ActiveState");
        int currentWeek = DEFAULT_INITIAL_WEEK;
        List<Integer> finalizedWeeks = new ArrayList<>();

        SalahPillar salah = null;
        FitnessPillar fitness = null;
        StudyPillar study = null;
        MindsetPillar mindset = null;

        for (String rawLine : lines) {
            if (rawLine == null) continue;
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            if (line.startsWith("META|")) {
                parseMetaLine(line, finalizedWeeks);
                Integer parsedWk = extractWeekIfPresent(line);
                if (parsedWk != null) {
                    currentWeek = parsedWk;
                }
                continue;
            }

            String[] parts = line.split("\\|", -1);
            String tag = parts[0].trim().toUpperCase(Locale.ROOT);

            switch (tag) {
                case "SALAH_EXT" -> salah = SalahPillar.fromExtendedStorageString(line);
                case "SALAH" -> salah = SalahPillar.fromStorageString(parts);
                case "FITNESS_EXT" -> fitness = FitnessPillar.fromExtendedStorageString(line);
                case "FITNESS" -> fitness = FitnessPillar.fromStorageString(parts);
                case "STUDY_EXT" -> study = StudyPillar.fromExtendedStorageString(line);
                case "STUDY" -> study = StudyPillar.fromStorageString(parts);
                case "MINDSET_EXT" -> mindset = MindsetPillar.fromExtendedStorageString(line);
                case "MINDSET" -> mindset = MindsetPillar.fromStorageString(parts);
                default -> lastLoadWarnings.add("Unrecognized state line ignored: " + tag);
            }
        }

        if (salah == null) {
            salah = new SalahPillar(35.0, 0.0, 0);
            lastLoadWarnings.add("SALAH record missing in state file; initialized default.");
        }
        if (fitness == null) {
            fitness = new FitnessPillar(4.0, 0.0, 0, 170.0, 75.0);
            lastLoadWarnings.add("FITNESS record missing in state file; initialized default.");
        }
        if (study == null) {
            study = new StudyPillar(15.0, 0.0, 0, StudyPillar.DEFAULT_FOCUS_TOPIC);
            lastLoadWarnings.add("STUDY record missing in state file; initialized default.");
        }
        if (mindset == null) {
            mindset = new MindsetPillar(14.0, 0.0, 0, MindsetPillar.DEFAULT_MOOD_RATING);
            lastLoadWarnings.add("MINDSET record missing in state file; initialized default.");
        }

        return new ActiveStateSnapshot(
                currentWeek,
                salah,
                fitness,
                study,
                mindset,
                finalizedWeeks
        );
    }

    private Integer extractWeekIfPresent(String metaLine) {
        String[] p = metaLine.split("\\|", -1);
        if (p.length >= 3 && "WEEK".equalsIgnoreCase(p[1].trim())) {
            try {
                int wk = Integer.parseInt(p[2].trim());
                return Math.max(MIN_WEEK_NUMBER, Math.min(MAX_WEEK_NUMBER, wk));
            } catch (NumberFormatException ex) {
                lastLoadWarnings.add("Invalid WEEK value in state metadata: " + p[2]);
            }
        }
        return null;
    }

    private void parseMetaLine(String metaLine, List<Integer> finalizedWeeks) {
        String[] p = metaLine.split("\\|", -1);
        if (p.length >= 3 && "FINALIZED_WEEKS".equalsIgnoreCase(p[1].trim()) && !p[2].isBlank()) {
            for (String token : p[2].split(",")) {
                try {
                    int w = Integer.parseInt(token.trim());
                    if (w >= MIN_WEEK_NUMBER && !finalizedWeeks.contains(w)) {
                        finalizedWeeks.add(w);
                    }
                } catch (NumberFormatException ignored) {
                    lastLoadWarnings.add("Ignored invalid finalized week token: " + token);
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Weekly History Save & Load
    // -------------------------------------------------------------------------

    public void appendWeeklyRecord(WeeklyRecord record)
            throws InvalidDataException, WeeklyCycleException {
        if (record == null) {
            throw InvalidDataException.nullOrBlank("weeklyRecord", "Cannot archive a null WeeklyRecord.");
        }
        ensureStorageReady();

        List<WeeklyRecord> existing = loadHistorySafelyForAppend(record.getWeekNumber());
        for (WeeklyRecord r : existing) {
            if (r.getWeekNumber() == record.getWeekNumber()) {
                throw WeeklyCycleException.alreadyFinalized(record.getWeekNumber());
            }
        }

        existing.add(record);
        existing.sort(Comparator.naturalOrder());
        saveAllWeeklyRecords(existing);
    }

    public void saveAllWeeklyRecords(List<WeeklyRecord> records)
            throws InvalidDataException, WeeklyCycleException {
        ensureStorageReady();
        List<WeeklyRecord> safeList = records == null
                ? Collections.emptyList()
                : WeeklyRecord.sortChronologically(records);

        List<String> lines = new ArrayList<>();
        lines.add("# PrimeSelf Archived Weekly Records");
        for (WeeklyRecord rec : safeList) {
            lines.add(rec.toStorageString());
        }

        try {
            writeLinesAtomically(historyFilePath, lines, "WeeklyHistory");
        } catch (InvalidDataException ex) {
            int wk = safeList.isEmpty() ? DEFAULT_INITIAL_WEEK : safeList.get(safeList.size() - 1).getWeekNumber();
            throw WeeklyCycleException.archiveFailure(wk, ex.getMessage(), ex);
        }
    }

    public List<WeeklyRecord> loadHistory() throws InvalidDataException {
        lastLoadWarnings.clear();
        ensureStorageReady();

        if (!Files.exists(historyFilePath)) {
            return Collections.emptyList();
        }

        List<String> lines = readLinesWithBackupFallback(historyFilePath, "WeeklyHistory");
        Map<Integer, WeeklyRecord> dedupedByWeek = new LinkedHashMap<>();

        for (String rawLine : lines) {
            if (rawLine == null) continue;
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            try {
                WeeklyRecord rec = parseHistoryLine(line);
                if (rec != null) {
                    dedupedByWeek.put(rec.getWeekNumber(), rec);
                }
            } catch (InvalidDataException ex) {
                lastLoadWarnings.add("Skipped malformed history line: " + ex.getMessage());
            }
        }

        List<WeeklyRecord> sorted = new ArrayList<>(dedupedByWeek.values());
        sorted.sort(Comparator.naturalOrder());
        return Collections.unmodifiableList(sorted);
    }

    private List<WeeklyRecord> loadHistorySafelyForAppend(int targetWeek) throws WeeklyCycleException {
        try {
            return new ArrayList<>(loadHistory());
        } catch (InvalidDataException ex) {
            throw WeeklyCycleException.archiveFailure(targetWeek, ex.getMessage(), ex);
        }
    }

    private WeeklyRecord parseHistoryLine(String line) throws InvalidDataException {
        if (line.startsWith("WEEK_RECORD|")) {
            return WeeklyRecord.fromStorageString(line);
        }
        // Fallback legacy comma/pipe format support:
        // week,date,salah,fitness,study,mindset,total,bmi,bmiCategory,rank
        String normalized = line.contains("|") && !line.startsWith("WEEK_RECORD|")
                ? line
                : line.replace(",", "|");
        String[] p = normalized.split("\\|", -1);
        if (p.length < 10) {
            throw InvalidDataException.corruptedStorage(
                    HISTORY_FILE_NAME,
                    "Expected at least 10 columns in weekly record.",
                    null
            );
        }
        int wk = Integer.parseInt(p[0].trim());
        LocalDate date = LocalDate.parse(p[1].trim(), DATE_FORMATTER);
        double s = Double.parseDouble(p[2].trim());
        double f = Double.parseDouble(p[3].trim());
        double st = Double.parseDouble(p[4].trim());
        double m = Double.parseDouble(p[5].trim());
        double tot = Double.parseDouble(p[6].trim());
        double bmi = Double.parseDouble(p[7].trim());
        String bmiCat = p[8].trim();
        String rank = p[9].trim();
        return new WeeklyRecord(wk, date, s, f, st, m, tot, bmi, bmiCat, rank);
    }

    // -------------------------------------------------------------------------
    // Atomic File I/O, Backup & Health Diagnostics
    // -------------------------------------------------------------------------

    private void writeLinesAtomically(Path targetFile, List<String> lines, String sourceLabel)
            throws InvalidDataException {
        Path tempFile = targetFile.resolveSibling(targetFile.getFileName().toString() + ".tmp");
        Path backupFile = targetFile.resolveSibling(targetFile.getFileName().toString() + BACKUP_SUFFIX);

        try (BufferedWriter writer = Files.newBufferedWriter(
                tempFile,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        )) {
            for (String line : lines) {
                writer.write(line);
                writer.newLine();
            }
            writer.flush();
        } catch (IOException ex) {
            tryDeleteQuietly(tempFile);
            throw InvalidDataException.corruptedStorage(
                    sourceLabel,
                    "Failed writing temporary file for " + targetFile.getFileName() + ": " + ex.getMessage(),
                    ex
            );
        }

        try {
            if (Files.exists(targetFile)) {
                Files.copy(targetFile, backupFile, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(
                    tempFile,
                    targetFile,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );
        } catch (IOException atomicEx) {
            try {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveEx) {
                tryDeleteQuietly(tempFile);
                throw InvalidDataException.corruptedStorage(
                        sourceLabel,
                        "Failed replacing " + targetFile.getFileName() + ": " + moveEx.getMessage(),
                        moveEx
                );
            }
        }
    }

    private List<String> readLinesWithBackupFallback(Path primaryFile, String sourceLabel)
            throws InvalidDataException {
        try {
            return readAllUtf8Lines(primaryFile);
        } catch (IOException primaryEx) {
            Path backupFile = primaryFile.resolveSibling(primaryFile.getFileName().toString() + BACKUP_SUFFIX);
            if (Files.exists(backupFile)) {
                try {
                    List<String> backupLines = readAllUtf8Lines(backupFile);
                    lastLoadWarnings.add("Recovered " + primaryFile.getFileName() + " from backup file.");
                    return backupLines;
                } catch (IOException backupEx) {
                    throw InvalidDataException.corruptedStorage(
                            sourceLabel,
                            "Primary and backup files unreadable for " + primaryFile.getFileName(),
                            backupEx
                    );
                }
            }
            throw InvalidDataException.corruptedStorage(
                    sourceLabel,
                    "Unable to read " + primaryFile.getFileName() + ": " + primaryEx.getMessage(),
                    primaryEx
            );
        }
    }

    private List<String> readAllUtf8Lines(Path file) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.add(line);
            }
        }
        return out;
    }

    private static void tryDeleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Best-effort cleanup
        }
    }

    public StorageHealthReport inspectHealth() {
        boolean dirExists = Files.exists(dataDirectory) && Files.isDirectory(dataDirectory);
        boolean stateExists = Files.exists(stateFilePath);
        boolean historyExists = Files.exists(historyFilePath);

        long stateSize = 0L;
        long historySize = 0L;
        int recordCount = 0;
        List<String> warnings = new ArrayList<>(lastLoadWarnings);

        if (stateExists) {
            try {
                stateSize = Files.size(stateFilePath);
            } catch (IOException ex) {
                warnings.add("Could not read state file size: " + ex.getMessage());
            }
        }
        if (historyExists) {
            try {
                historySize = Files.size(historyFilePath);
                List<WeeklyRecord> recs = loadHistory();
                recordCount = recs.size();
                warnings.addAll(lastLoadWarnings);
            } catch (IOException | InvalidDataException ex) {
                warnings.add("History inspection issue: " + ex.getMessage());
            }
        }

        return new StorageHealthReport(
                dataDirectory,
                stateFilePath,
                historyFilePath,
                dirExists,
                stateExists,
                historyExists,
                stateSize,
                historySize,
                recordCount,
                warnings
        );
    }

    @Override
    public String toString() {
        return "StorageManager{" +
                "dataDirectory=" + dataDirectory +
                ", stateFile=" + stateFilePath.getFileName() +
                ", historyFile=" + historyFilePath.getFileName() +
                '}';
    }
}
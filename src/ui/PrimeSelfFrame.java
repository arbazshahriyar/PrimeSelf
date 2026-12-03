package ui;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import exception.InvalidDataException;
import exception.WeeklyCycleException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import model.FitnessPillar;
import model.FitnessPillar.IntensityLevel;
import model.FitnessPillar.PersonalRecord;
import model.FitnessPillar.WorkoutCategory;
import model.FitnessPillar.WorkoutSession;
import model.FitnessPillar.WorkoutTemplate;
import model.MindsetPillar;
import model.MindsetPillar.MindsetCheckInEntry;
import model.Pillar;
import model.SalahPillar;
import model.SalahPillar.PrayerLogEntry;
import model.StudyPillar;
import model.StudyPillar.FocusQuality;
import model.StudyPillar.StudySessionEntry;
import model.WeeklyRecord;
import service.PrimeSelfService;

/**
 * Main Swing desktop window for {@code PrimeSelf} with a clean dark slate palette,
 * roomy tab headers, unclipped status summaries, pillar logging controls,
 * weekly history inspection, target configuration, and weekly cycle finalization.
 */
public class PrimeSelfFrame extends JFrame {

    private static final Color BG_APP = new Color(15, 19, 26);
    private static final Color BG_SURFACE = new Color(23, 29, 39);
    private static final Color BG_ELEVATED = new Color(32, 40, 54);
    private static final Color BG_INPUT = new Color(38, 47, 63);
    private static final Color BORDER_SUBTLE = new Color(48, 59, 78);

    private static final Color ACCENT_GOLD = new Color(232, 181, 52);
    private static final Color ACCENT_TEAL = new Color(48, 196, 168);
    private static final Color ACCENT_BLUE = new Color(96, 165, 250);
    private static final Color ACCENT_PURPLE = new Color(192, 132, 252);

    private static final Color TEXT_PRIMARY = new Color(241, 245, 249);
    private static final Color TEXT_SECONDARY = new Color(148, 163, 184);
    private static final Color INK_DARK = new Color(15, 23, 42);

    private static final Font FONT_BRAND = new Font("SansSerif", Font.BOLD, 24);
    private static final Font FONT_SCORE_HERO = new Font("SansSerif", Font.BOLD, 26);
    private static final Font FONT_CARD_SCORE = new Font("SansSerif", Font.BOLD, 17);
    private static final Font FONT_SECTION = new Font("SansSerif", Font.BOLD, 14);
    private static final Font FONT_LABEL = new Font("SansSerif", Font.PLAIN, 13);
    private static final Font FONT_BOLD_SM = new Font("SansSerif", Font.BOLD, 12);
    private static final Font FONT_MONO = new Font("Monospaced", Font.PLAIN, 12);

    private final PrimeSelfService service;
    private JTabbedPane mainTabs;

    // Header & Overview components
    private JLabel weekLabel;
    private JLabel totalScoreLabel;
    private JLabel rankLabel;
    private JTextArea guidanceArea;

    private JProgressBar salahBar;
    private JLabel salahScoreLabel;
    private JLabel salahStatusLabel;

    private JProgressBar fitnessBar;
    private JLabel fitnessScoreLabel;
    private JLabel fitnessStatusLabel;

    private JProgressBar studyBar;
    private JLabel studyScoreLabel;
    private JLabel studyStatusLabel;

    private JProgressBar mindsetBar;
    private JLabel mindsetScoreLabel;
    private JLabel mindsetStatusLabel;

    // Salah tab components
    private final JCheckBox[] prayerBoxes = new JCheckBox[5];
    private JSpinner prayerQuickLogSpinner;
    private JCheckBox salahJamaahBox;
    private JCheckBox salahOnTimeBox;
    private JTextField salahNoteField;
    private JTextArea salahLogArea;

    // Fitness tab components
    private JSpinner workoutSessionSpinner;
    private JComboBox<WorkoutCategory> workoutCategoryCombo;
    private JComboBox<IntensityLevel> workoutIntensityCombo;
    private JSpinner workoutMinutesSpinner;
    private JSpinner workoutRpeSpinner;
    private JTextField workoutNotesField;
    private JComboBox<String> workoutTemplateCombo;

    private JTextField heightCmField;
    private JTextField weightKgField;
    private JTextField targetWeightKgField;
    private JLabel bmiResultLabel;
    private JLabel weightGoalLabel;
    private JLabel hydrationLabel;
    private JLabel stepsLabel;
    private JLabel readinessLabel;
    private JTextArea fitnessLogArea;

    // Study tab components
    private JTextField studyHoursField;
    private JTextField studyTopicField;
    private JComboBox<FocusQuality> studyQualityCombo;
    private JSpinner studyBlocksSpinner;
    private JTextField studyNotesField;
    private JTextArea studyLogArea;

    // Mindset tab components
    private JTextField habitCountField;
    private JComboBox<Integer> moodCombo;
    private JTextField mindsetReflectionField;
    private JTextArea mindsetLogArea;

    // History & Targets tab components
    private JTextField salahTargetField;
    private JTextField fitnessTargetField;
    private JTextField studyTargetField;
    private JTextField mindsetTargetField;
    private DefaultTableModel historyTableModel;
    private JTable historyTable;
    private JTextArea historyDetailArea;

    public PrimeSelfFrame(PrimeSelfService service) {
        if (service == null) {
            throw new IllegalArgumentException("PrimeSelfService must not be null.");
        }
        this.service = service;

        setTitle("PrimeSelf — Weekly Discipline Tracker");
        setSize(1120, 780);
        setMinimumSize(new Dimension(980, 680));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 14, 10, 14));
        setContentPane(root);

        root.add(buildHeaderPanel(), BorderLayout.NORTH);
        root.add(buildTabs(), BorderLayout.CENTER);
        root.add(buildFooterPanel(), BorderLayout.SOUTH);

        refreshAllViews();
    }

    // -------------------------------------------------------------------------
    // Header, Tabs & Footer
    // -------------------------------------------------------------------------

    private JPanel buildHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(16, 4));
        header.setBackground(BG_SURFACE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, ACCENT_GOLD),
                new EmptyBorder(12, 18, 12, 18)
        ));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("PRIMESELF");
        title.setFont(FONT_BRAND);
        title.setForeground(ACCENT_GOLD);

        weekLabel = new JLabel("Week 1");
        weekLabel.setFont(FONT_BOLD_SM);
        weekLabel.setForeground(TEXT_SECONDARY);

        left.add(title);
        left.add(Box.createVerticalStrut(2));
        left.add(weekLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 4));
        right.setOpaque(false);

        totalScoreLabel = new JLabel("0.0 / 100");
        totalScoreLabel.setFont(FONT_SCORE_HERO);
        totalScoreLabel.setForeground(TEXT_PRIMARY);

        rankLabel = new JLabel("Recovery Tier");
        rankLabel.setFont(FONT_BOLD_SM);
        rankLabel.setForeground(ACCENT_TEAL);
        rankLabel.setOpaque(true);
        rankLabel.setBackground(BG_ELEVATED);
        rankLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT_TEAL, 1, true),
                new EmptyBorder(5, 12, 5, 12)
        ));

        right.add(totalScoreLabel);
        right.add(rankLabel);

        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JTabbedPane buildTabs() {
        mainTabs = new JTabbedPane(JTabbedPane.TOP);
        mainTabs.setFont(FONT_BOLD_SM);
        mainTabs.setBackground(BG_APP);
        mainTabs.setForeground(TEXT_PRIMARY);
        mainTabs.setBorder(new EmptyBorder(2, 0, 0, 0));

        mainTabs.addTab("Overview", buildOverviewTab());
        mainTabs.addTab("Salah", buildSalahTab());
        mainTabs.addTab("Fitness", buildFitnessTab());
        mainTabs.addTab("Study", buildStudyTab());
        mainTabs.addTab("Mindset", buildMindsetTab());
        mainTabs.addTab("History", buildHistoryAndTargetsTab());

        for (int i = 0; i < mainTabs.getTabCount(); i++) {
            JLabel tabLabel = new JLabel(mainTabs.getTitleAt(i));
            tabLabel.setFont(FONT_BOLD_SM);
            tabLabel.setBorder(new EmptyBorder(8, 16, 8, 16));
            mainTabs.setTabComponentAt(i, tabLabel);
        }

        mainTabs.addChangeListener(e -> syncTabHeaderStyles());
        syncTabHeaderStyles();
        return mainTabs;
    }

    private void syncTabHeaderStyles() {
        if (mainTabs == null) return;
        int selected = mainTabs.getSelectedIndex();
        for (int i = 0; i < mainTabs.getTabCount(); i++) {
            Component comp = mainTabs.getTabComponentAt(i);
            if (comp instanceof JLabel lbl) {
                boolean active = (i == selected);
                lbl.setForeground(active ? ACCENT_GOLD : TEXT_SECONDARY);
                lbl.setFont(new Font("SansSerif", active ? Font.BOLD : Font.PLAIN, 13));
            }
        }
    }

    private JPanel buildFooterPanel() {
        JPanel footer = new JPanel(new BorderLayout(12, 6));
        footer.setBackground(BG_SURFACE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(8, 14, 8, 14)
        ));

        JPanel leftActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftActions.setOpaque(false);

        JButton saveBtn = createSolidButton("Save State", ACCENT_TEAL, INK_DARK);
        saveBtn.addActionListener(e -> runAction(service::saveState, "Current state saved to disk."));

        JButton summaryBtn = createGhostButton("Executive Summary");
        summaryBtn.addActionListener(e -> showInfoDialog(
                "Week " + service.getCurrentWeek() + " Summary",
                service.formatWeeklyExecutiveSummary()
        ));

        leftActions.add(saveBtn);
        leftActions.add(summaryBtn);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        rightActions.setOpaque(false);

        JButton finalizeBtn = createSolidButton("Finalize Week & Start Next", ACCENT_GOLD, INK_DARK);
        finalizeBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                    this,
                    "Archive Week " + service.getCurrentWeek() + " ("
                            + String.format(Locale.ROOT, "%.1f / 100", service.getTotalScoreOutOf100())
                            + ") and start the next weekly cycle?",
                    "Confirm Weekly Finalization",
                    JOptionPane.YES_NO_OPTION
            );
            if (confirm == JOptionPane.YES_OPTION) {
                try {
                    WeeklyRecord rec = service.finalizeWeekAndStartNext();
                    refreshAllViews();
                    showInfoDialog(
                            "Week Finalized",
                            "Archived Week " + rec.getWeekNumber()
                                    + " with score " + String.format(Locale.ROOT, "%.1f", rec.getTotalScore())
                                    + " (" + rec.getRankLabel() + "). Now on Week " + service.getCurrentWeek() + "."
                    );
                } catch (WeeklyCycleException | InvalidDataException ex) {
                    showError(ex.getMessage());
                }
            }
        });

        rightActions.add(finalizeBtn);

        footer.add(leftActions, BorderLayout.WEST);
        footer.add(rightActions, BorderLayout.EAST);
        return footer;
    }

    // -------------------------------------------------------------------------
    // Overview Tab
    // -------------------------------------------------------------------------

    private JPanel buildOverviewTab() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBackground(BG_APP);
        panel.setBorder(new EmptyBorder(10, 2, 4, 2));

        JPanel grid = new JPanel(new GridLayout(2, 2, 14, 14));
        grid.setOpaque(false);

        salahBar = createProgressBar(ACCENT_TEAL);
        salahScoreLabel = createScoreLabel(ACCENT_TEAL);
        salahStatusLabel = createStatusLabel();
        grid.add(createPillarCard("Salah", "Spiritual Anchor", ACCENT_TEAL, salahBar, salahScoreLabel, salahStatusLabel));

        fitnessBar = createProgressBar(ACCENT_GOLD);
        fitnessScoreLabel = createScoreLabel(ACCENT_GOLD);
        fitnessStatusLabel = createStatusLabel();
        grid.add(createPillarCard("Fitness", "Body & Vitality", ACCENT_GOLD, fitnessBar, fitnessScoreLabel, fitnessStatusLabel));

        studyBar = createProgressBar(ACCENT_BLUE);
        studyScoreLabel = createScoreLabel(ACCENT_BLUE);
        studyStatusLabel = createStatusLabel();
        grid.add(createPillarCard("Study", "Knowledge & Mastery", ACCENT_BLUE, studyBar, studyScoreLabel, studyStatusLabel));

        mindsetBar = createProgressBar(ACCENT_PURPLE);
        mindsetScoreLabel = createScoreLabel(ACCENT_PURPLE);
        mindsetStatusLabel = createStatusLabel();
        grid.add(createPillarCard("Mindset", "Clarity & Discipline", ACCENT_PURPLE, mindsetBar, mindsetScoreLabel, mindsetStatusLabel));

        JPanel guidanceCard = new JPanel(new BorderLayout(8, 6));
        guidanceCard.setBackground(BG_SURFACE);
        guidanceCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, ACCENT_GOLD),
                new EmptyBorder(12, 16, 12, 16)
        ));

        JLabel gTitle = new JLabel("PRIORITY GUIDANCE");
        gTitle.setFont(FONT_BOLD_SM);
        gTitle.setForeground(ACCENT_GOLD);

        guidanceArea = new JTextArea(2, 50);
        guidanceArea.setEditable(false);
        guidanceArea.setLineWrap(true);
        guidanceArea.setWrapStyleWord(true);
        guidanceArea.setFont(FONT_LABEL);
        guidanceArea.setBackground(BG_SURFACE);
        guidanceArea.setForeground(TEXT_PRIMARY);

        guidanceCard.add(gTitle, BorderLayout.NORTH);
        guidanceCard.add(guidanceArea, BorderLayout.CENTER);

        panel.add(grid, BorderLayout.CENTER);
        panel.add(guidanceCard, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createPillarCard(
            String name,
            String motto,
            Color accent,
            JProgressBar bar,
            JLabel scoreLbl,
            JLabel statusLbl
    ) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(BG_SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 1, 1, 1, accent),
                new EmptyBorder(14, 16, 14, 16)
        ));

        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setOpaque(false);

        JLabel title = new JLabel(name + "  •  " + motto);
        title.setFont(FONT_SECTION);
        title.setForeground(TEXT_PRIMARY);

        topRow.add(title, BorderLayout.WEST);
        topRow.add(scoreLbl, BorderLayout.EAST);

        card.add(topRow);
        card.add(Box.createVerticalStrut(12));
        card.add(bar);
        card.add(Box.createVerticalStrut(12));
        card.add(statusLbl);
        return card;
    }

    // -------------------------------------------------------------------------
    // Salah Tab
    // -------------------------------------------------------------------------

    private JPanel buildSalahTab() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 2, 4, 2));

        JPanel panel = createFormCard("Salah Tracker — 5 Daily Prayers");
        GridBagConstraints gbc = baseGbc();

        String[] prayers = SalahPillar.getPrayerNames();
        JPanel checkPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        checkPanel.setOpaque(false);
        for (int i = 0; i < prayers.length; i++) {
            JCheckBox cb = new JCheckBox(prayers[i]);
            cb.setFont(FONT_BOLD_SM);
            cb.setForeground(TEXT_PRIMARY);
            cb.setOpaque(false);
            prayerBoxes[i] = cb;
            checkPanel.add(cb);
        }

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        panel.add(createFieldLabel("Today's prayer checklist:"), gbc);

        gbc.gridy = 1;
        panel.add(checkPanel, gbc);

        JPanel optionsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 2));
        optionsPanel.setOpaque(false);
        salahJamaahBox = new JCheckBox("In Congregation (Jama'ah)");
        salahJamaahBox.setFont(FONT_LABEL);
        salahJamaahBox.setForeground(TEXT_PRIMARY);
        salahJamaahBox.setOpaque(false);

        salahOnTimeBox = new JCheckBox("On Time");
        salahOnTimeBox.setSelected(true);
        salahOnTimeBox.setFont(FONT_LABEL);
        salahOnTimeBox.setForeground(TEXT_PRIMARY);
        salahOnTimeBox.setOpaque(false);

        optionsPanel.add(salahJamaahBox);
        optionsPanel.add(salahOnTimeBox);

        gbc.gridy = 2;
        panel.add(optionsPanel, gbc);

        gbc.gridy = 3; gbc.gridwidth = 1;
        panel.add(createFieldLabel("Reflection / note:"), gbc);
        salahNoteField = createInputField(24);
        gbc.gridx = 1;
        panel.add(salahNoteField, gbc);

        JButton savePrayersBtn = createSolidButton("Save Today's Prayers", ACCENT_TEAL, INK_DARK);
        savePrayersBtn.addActionListener(e -> {
            boolean[] states = new boolean[5];
            for (int i = 0; i < 5; i++) {
                states[i] = prayerBoxes[i].isSelected();
            }
            boolean jamaah = salahJamaahBox.isSelected();
            boolean onTime = salahOnTimeBox.isSelected();
            String note = salahNoteField.getText().trim();
            runAction(() -> {
                service.saveTodayPrayers(states, jamaah, onTime, note);
                salahNoteField.setText("");
            }, "Today's Salah checklist updated.");
        });

        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        panel.add(savePrayersBtn, gbc);

        gbc.gridy = 5; gbc.gridwidth = 1;
        panel.add(createFieldLabel("Quick-log additional prayers:"), gbc);

        prayerQuickLogSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 25, 1));
        styleSpinner(prayerQuickLogSpinner);
        gbc.gridx = 1;
        panel.add(prayerQuickLogSpinner, gbc);

        JButton quickLogBtn = createSolidButton("Log Prayers", ACCENT_GOLD, INK_DARK);
        quickLogBtn.addActionListener(e -> {
            int count = (Integer) prayerQuickLogSpinner.getValue();
            boolean jamaah = salahJamaahBox.isSelected();
            boolean onTime = salahOnTimeBox.isSelected();
            String note = salahNoteField.getText().trim();
            runAction(() -> service.logPrayers(count, jamaah, onTime, note),
                    "Logged " + count + " prayer(s).");
        });

        gbc.gridx = 0; gbc.gridy = 6; gbc.gridwidth = 2;
        panel.add(quickLogBtn, gbc);

        salahLogArea = createLogArea(6);
        JScrollPane logScroll = createTitledScrollPane(salahLogArea, "Salah Checklist & Recent Logs");

        root.add(panel, BorderLayout.NORTH);
        root.add(logScroll, BorderLayout.CENTER);
        return root;
    }

    // -------------------------------------------------------------------------
    // Fitness Tab
    // -------------------------------------------------------------------------

    private JPanel buildFitnessTab() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 2, 4, 2));

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 14, 14));
        topGrid.setOpaque(false);

        JPanel workoutCard = createFormCard("Workout Session & Templates");
        GridBagConstraints wGbc = baseGbc();

        wGbc.gridx = 0; wGbc.gridy = 0;
        workoutCard.add(createFieldLabel("Category:"), wGbc);
        workoutCategoryCombo = new JComboBox<>(WorkoutCategory.values());
        styleCombo(workoutCategoryCombo);
        wGbc.gridx = 1;
        workoutCard.add(workoutCategoryCombo, wGbc);

        wGbc.gridx = 0; wGbc.gridy = 1;
        workoutCard.add(createFieldLabel("Intensity:"), wGbc);
        workoutIntensityCombo = new JComboBox<>(IntensityLevel.values());
        workoutIntensityCombo.setSelectedItem(IntensityLevel.MODERATE);
        styleCombo(workoutIntensityCombo);
        wGbc.gridx = 1;
        workoutCard.add(workoutIntensityCombo, wGbc);

        wGbc.gridx = 0; wGbc.gridy = 2;
        workoutCard.add(createFieldLabel("Duration (min):"), wGbc);
        workoutMinutesSpinner = new JSpinner(new SpinnerNumberModel(40, 5, 300, 5));
        styleSpinner(workoutMinutesSpinner);
        wGbc.gridx = 1;
        workoutCard.add(workoutMinutesSpinner, wGbc);

        wGbc.gridx = 0; wGbc.gridy = 3;
        workoutCard.add(createFieldLabel("Effort / RPE (1–10):"), wGbc);
        workoutRpeSpinner = new JSpinner(new SpinnerNumberModel(7.0, 1.0, 10.0, 0.5));
        styleSpinner(workoutRpeSpinner);
        wGbc.gridx = 1;
        workoutCard.add(workoutRpeSpinner, wGbc);

        wGbc.gridx = 0; wGbc.gridy = 4;
        workoutCard.add(createFieldLabel("Session credit:"), wGbc);
        workoutSessionSpinner = new JSpinner(new SpinnerNumberModel(1.0, 0.5, 10.0, 0.5));
        styleSpinner(workoutSessionSpinner);
        wGbc.gridx = 1;
        workoutCard.add(workoutSessionSpinner, wGbc);

        wGbc.gridx = 0; wGbc.gridy = 5;
        workoutCard.add(createFieldLabel("Notes:"), wGbc);
        workoutNotesField = createInputField(16);
        wGbc.gridx = 1;
        workoutCard.add(workoutNotesField, wGbc);

        JPanel logBtnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        logBtnRow.setOpaque(false);

        JButton logDetailedBtn = createSolidButton("Log Session", ACCENT_TEAL, INK_DARK);
        logDetailedBtn.addActionListener(e -> {
            WorkoutCategory cat = (WorkoutCategory) workoutCategoryCombo.getSelectedItem();
            IntensityLevel inten = (IntensityLevel) workoutIntensityCombo.getSelectedItem();
            int mins = (Integer) workoutMinutesSpinner.getValue();
            double rpe = (Double) workoutRpeSpinner.getValue();
            double sessions = (Double) workoutSessionSpinner.getValue();
            String notes = workoutNotesField.getText().trim();

            runAction(() -> {
                service.logDetailedFitnessSession(cat, inten, mins, rpe, notes, List.of(), sessions);
                workoutNotesField.setText("");
            }, "Logged " + cat.getDisplayName() + " (" + mins + " min).");
        });

        JButton undoBtn = createGhostButton("Undo Last");
        undoBtn.addActionListener(e -> {
            WorkoutSession removed = service.getFitnessPillar().undoLastSession();
            if (removed == null) {
                showError("No detailed workout session to undo.");
            } else {
                runAction(service::saveState, "Undid session: " + removed.toCompactSummary());
            }
        });

        logBtnRow.add(logDetailedBtn);
        logBtnRow.add(undoBtn);

        wGbc.gridx = 0; wGbc.gridy = 6; wGbc.gridwidth = 2;
        workoutCard.add(logBtnRow, wGbc);

        wGbc.gridy = 7; wGbc.gridwidth = 1;
        workoutCard.add(createFieldLabel("Routine template:"), wGbc);

        workoutTemplateCombo = new JComboBox<>();
        styleCombo(workoutTemplateCombo);
        reloadTemplateCombo(service.getFitnessPillar());
        wGbc.gridx = 1;
        workoutCard.add(workoutTemplateCombo, wGbc);

        JButton useTemplateBtn = createSolidButton("Log From Template", ACCENT_GOLD, INK_DARK);
        useTemplateBtn.addActionListener(e -> {
            Object selected = workoutTemplateCombo.getSelectedItem();
            if (selected == null) return;
            String tplName = selected.toString();
            runAction(() -> {
                service.getFitnessPillar().logSessionFromTemplate(tplName);
                service.saveState();
            }, "Logged template: " + tplName);
        });
        wGbc.gridx = 0; wGbc.gridy = 8; wGbc.gridwidth = 2;
        workoutCard.add(useTemplateBtn, wGbc);

        JPanel bodyCard = createFormCard("Body Metrics, Target Weight & Daily Habits");
        GridBagConstraints bGbc = baseGbc();

        bGbc.gridx = 0; bGbc.gridy = 0;
        bodyCard.add(createFieldLabel("Height (cm):"), bGbc);
        heightCmField = createInputField(10);
        bGbc.gridx = 1;
        bodyCard.add(heightCmField, bGbc);

        bGbc.gridx = 0; bGbc.gridy = 1;
        bodyCard.add(createFieldLabel("Current weight (kg):"), bGbc);
        weightKgField = createInputField(10);
        bGbc.gridx = 1;
        bodyCard.add(weightKgField, bGbc);

        bGbc.gridx = 0; bGbc.gridy = 2;
        bodyCard.add(createFieldLabel("Target weight (kg):"), bGbc);
        targetWeightKgField = createInputField(10);
        bGbc.gridx = 1;
        bodyCard.add(targetWeightKgField, bGbc);

        JButton updateMetricsBtn = createSolidButton("Update Metrics & Goal", ACCENT_GOLD, INK_DARK);
        updateMetricsBtn.addActionListener(e -> {
            try {
                double h = Double.parseDouble(heightCmField.getText().trim());
                double w = Double.parseDouble(weightKgField.getText().trim());
                double t = Double.parseDouble(targetWeightKgField.getText().trim());
                runAction(() -> service.updateBodyMetrics(h, w, t, "Updated in Fitness tab"),
                        "Body metrics, BMI, and target weight updated.");
            } catch (NumberFormatException ex) {
                showError("Please enter valid numbers for height, current weight, and target weight.");
            }
        });
        bGbc.gridx = 0; bGbc.gridy = 3; bGbc.gridwidth = 2;
        bodyCard.add(updateMetricsBtn, bGbc);

        bmiResultLabel = new JLabel("BMI: --");
        bmiResultLabel.setFont(FONT_BOLD_SM);
        bmiResultLabel.setForeground(ACCENT_TEAL);
        bGbc.gridy = 4;
        bodyCard.add(bmiResultLabel, bGbc);

        weightGoalLabel = new JLabel("Target delta: --");
        weightGoalLabel.setFont(FONT_BOLD_SM);
        weightGoalLabel.setForeground(ACCENT_GOLD);
        bGbc.gridy = 5;
        bodyCard.add(weightGoalLabel, bGbc);

        hydrationLabel = new JLabel("Water: 0 / 2500 ml");
        hydrationLabel.setFont(FONT_LABEL);
        hydrationLabel.setForeground(TEXT_PRIMARY);
        bGbc.gridy = 6; bGbc.gridwidth = 1;
        bodyCard.add(hydrationLabel, bGbc);

        JPanel waterBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        waterBtns.setOpaque(false);
        JButton addWaterBtn = createSolidButton("+250 ml", ACCENT_TEAL, INK_DARK);
        addWaterBtn.addActionListener(e -> runAction(() -> {
            service.getFitnessPillar().addWaterMl(250);
            service.saveState();
        }, "Added 250 ml water."));
        JButton resetWaterBtn = createGhostButton("Reset");
        resetWaterBtn.addActionListener(e -> runAction(() -> {
            service.getFitnessPillar().resetDailyWater();
            service.saveState();
        }, "Daily water counter reset."));
        waterBtns.add(addWaterBtn);
        waterBtns.add(resetWaterBtn);
        bGbc.gridx = 1;
        bodyCard.add(waterBtns, bGbc);

        stepsLabel = new JLabel("Steps: 0 / 8000");
        stepsLabel.setFont(FONT_LABEL);
        stepsLabel.setForeground(TEXT_PRIMARY);
        bGbc.gridx = 0; bGbc.gridy = 7;
        bodyCard.add(stepsLabel, bGbc);

        JButton addStepsBtn = createSolidButton("+1,000 Steps", ACCENT_GOLD, INK_DARK);
        addStepsBtn.addActionListener(e -> runAction(() -> {
            service.getFitnessPillar().addSteps(1000);
            service.saveState();
        }, "Added 1,000 steps."));
        bGbc.gridx = 1;
        bodyCard.add(addStepsBtn, bGbc);

        readinessLabel = new JLabel("Readiness: --");
        readinessLabel.setFont(FONT_BOLD_SM);
        readinessLabel.setForeground(TEXT_SECONDARY);
        bGbc.gridx = 0; bGbc.gridy = 8; bGbc.gridwidth = 2;
        bodyCard.add(readinessLabel, bGbc);

        topGrid.add(workoutCard);
        topGrid.add(bodyCard);

        fitnessLogArea = createLogArea(6);
        JScrollPane logScroll = createTitledScrollPane(fitnessLogArea, "Recent Sessions & Personal Records");

        root.add(topGrid, BorderLayout.CENTER);
        root.add(logScroll, BorderLayout.SOUTH);
        return root;
    }

    private void reloadTemplateCombo(FitnessPillar fitness) {
        if (workoutTemplateCombo == null || fitness == null) return;
        Object prev = workoutTemplateCombo.getSelectedItem();
        workoutTemplateCombo.removeAllItems();
        for (WorkoutTemplate tpl : fitness.getWorkoutTemplates()) {
            workoutTemplateCombo.addItem(tpl.getName());
        }
        if (prev != null) {
            workoutTemplateCombo.setSelectedItem(prev);
        }
    }

    // -------------------------------------------------------------------------
    // Study Tab
    // -------------------------------------------------------------------------

    private JPanel buildStudyTab() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 2, 4, 2));

        JPanel panel = createFormCard("Study & Deep Focus Tracker");
        GridBagConstraints gbc = baseGbc();

        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(createFieldLabel("Study hours completed:"), gbc);
        studyHoursField = createInputField(14);
        studyHoursField.setText("1.5");
        gbc.gridx = 1;
        panel.add(studyHoursField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(createFieldLabel("Focus topic / subject:"), gbc);
        studyTopicField = createInputField(22);
        studyTopicField.setText("Core Concepts");
        gbc.gridx = 1;
        panel.add(studyTopicField, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        panel.add(createFieldLabel("Focus quality:"), gbc);
        studyQualityCombo = new JComboBox<>(FocusQuality.values());
        studyQualityCombo.setSelectedItem(FocusQuality.STEADY);
        styleCombo(studyQualityCombo);
        gbc.gridx = 1;
        panel.add(studyQualityCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 3;
        panel.add(createFieldLabel("Focus blocks:"), gbc);
        studyBlocksSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 30, 1));
        styleSpinner(studyBlocksSpinner);
        gbc.gridx = 1;
        panel.add(studyBlocksSpinner, gbc);

        gbc.gridx = 0; gbc.gridy = 4;
        panel.add(createFieldLabel("Session notes:"), gbc);
        studyNotesField = createInputField(24);
        gbc.gridx = 1;
        panel.add(studyNotesField, gbc);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        btnRow.setOpaque(false);

        JButton logStudyBtn = createSolidButton("Log Study Session", ACCENT_TEAL, INK_DARK);
        logStudyBtn.addActionListener(e -> {
            try {
                double hrs = Double.parseDouble(studyHoursField.getText().trim());
                String topic = studyTopicField.getText().trim();
                FocusQuality quality = (FocusQuality) studyQualityCombo.getSelectedItem();
                int blocks = (Integer) studyBlocksSpinner.getValue();
                String notes = studyNotesField.getText().trim();

                runAction(() -> {
                    service.logDetailedStudySession(hrs, topic, quality, blocks, notes);
                    studyNotesField.setText("");
                }, "Logged " + hrs + " study hour(s).");
            } catch (NumberFormatException ex) {
                showError("Please enter a valid number of study hours.");
            }
        });

        JButton undoStudyBtn = createGhostButton("Undo Last");
        undoStudyBtn.addActionListener(e -> {
            StudySessionEntry removed = service.getStudyPillar().undoLastStudySession();
            if (removed == null) {
                showError("No study session to undo.");
            } else {
                runAction(service::saveState, "Undid study session: " + removed.toCompactSummary());
            }
        });

        btnRow.add(logStudyBtn);
        btnRow.add(undoStudyBtn);

        gbc.gridx = 0; gbc.gridy = 5; gbc.gridwidth = 2;
        panel.add(btnRow, gbc);

        studyLogArea = createLogArea(6);
        JScrollPane logScroll = createTitledScrollPane(studyLogArea, "Recent Study Sessions & Topic Summary");

        root.add(panel, BorderLayout.NORTH);
        root.add(logScroll, BorderLayout.CENTER);
        return root;
    }

    // -------------------------------------------------------------------------
    // Mindset Tab
    // -------------------------------------------------------------------------

    private JPanel buildMindsetTab() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 2, 4, 2));

        JPanel panel = createFormCard("Mindset & Discipline Check-In");
        GridBagConstraints gbc = baseGbc();

        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(createFieldLabel("Habits completed:"), gbc);
        habitCountField = createInputField(14);
        habitCountField.setText("1");
        gbc.gridx = 1;
        panel.add(habitCountField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(createFieldLabel("Mood / focus rating (1–5):"), gbc);
        moodCombo = new JComboBox<>(new Integer[]{1, 2, 3, 4, 5});
        moodCombo.setSelectedItem(3);
        styleCombo(moodCombo);
        gbc.gridx = 1;
        panel.add(moodCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        panel.add(createFieldLabel("Reflection note:"), gbc);
        mindsetReflectionField = createInputField(24);
        gbc.gridx = 1;
        panel.add(mindsetReflectionField, gbc);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        btnRow.setOpaque(false);

        JButton logMindsetBtn = createSolidButton("Log Check-In", ACCENT_TEAL, INK_DARK);
        logMindsetBtn.addActionListener(e -> {
            try {
                double habits = Double.parseDouble(habitCountField.getText().trim());
                int mood = (Integer) moodCombo.getSelectedItem();
                String note = mindsetReflectionField.getText().trim();

                runAction(() -> {
                    service.logDetailedMindsetCheckIn(habits, mood, note);
                    mindsetReflectionField.setText("");
                }, "Mindset check-in recorded.");
            } catch (NumberFormatException ex) {
                showError("Please enter a valid number for habits completed.");
            }
        });

        JButton undoMindsetBtn = createGhostButton("Undo Last");
        undoMindsetBtn.addActionListener(e -> {
            MindsetCheckInEntry removed = service.getMindsetPillar().undoLastCheckIn();
            if (removed == null) {
                showError("No mindset check-in to undo.");
            } else {
                runAction(service::saveState, "Undid check-in: " + removed.toCompactSummary());
            }
        });

        btnRow.add(logMindsetBtn);
        btnRow.add(undoMindsetBtn);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2;
        panel.add(btnRow, gbc);

        mindsetLogArea = createLogArea(6);
        JScrollPane logScroll = createTitledScrollPane(mindsetLogArea, "Recent Mindset Check-Ins");

        root.add(panel, BorderLayout.NORTH);
        root.add(logScroll, BorderLayout.CENTER);
        return root;
    }

    // -------------------------------------------------------------------------
    // History & Targets Tab
    // -------------------------------------------------------------------------

    private JPanel buildHistoryAndTargetsTab() {
        JPanel container = new JPanel(new BorderLayout(12, 12));
        container.setBackground(BG_APP);
        container.setBorder(new EmptyBorder(10, 2, 4, 2));

        historyTableModel = new DefaultTableModel(
                new String[]{"Week", "Date", "Salah", "Fitness", "Study", "Mindset", "Total", "BMI", "Rank"},
                0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        historyTable = new JTable(historyTableModel);
        historyTable.setBackground(BG_SURFACE);
        historyTable.setForeground(TEXT_PRIMARY);
        historyTable.setGridColor(BORDER_SUBTLE);
        historyTable.setRowHeight(26);
        historyTable.setFont(FONT_LABEL);
        historyTable.setSelectionBackground(BG_INPUT);
        historyTable.setSelectionForeground(ACCENT_GOLD);
        historyTable.getTableHeader().setBackground(BG_ELEVATED);
        historyTable.getTableHeader().setForeground(ACCENT_GOLD);
        historyTable.getTableHeader().setFont(FONT_BOLD_SM);

        DefaultTableCellRenderer cellRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(
                    JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column
            ) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                c.setFont(FONT_LABEL);
                if (isSelected) {
                    c.setBackground(BG_INPUT);
                    c.setForeground(ACCENT_GOLD);
                } else {
                    c.setBackground(row % 2 == 0 ? BG_SURFACE : BG_ELEVATED);
                    c.setForeground(TEXT_PRIMARY);
                }
                return c;
            }
        };
        historyTable.setDefaultRenderer(Object.class, cellRenderer);

        historyDetailArea = createLogArea(3);
        historyTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedHistoryDetail();
            }
        });

        JPanel historyCenter = new JPanel(new BorderLayout(8, 8));
        historyCenter.setOpaque(false);

        JScrollPane tableScroll = new JScrollPane(historyTable);
        tableScroll.getViewport().setBackground(BG_SURFACE);
        tableScroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                BorderFactory.createTitledBorder(
                        BorderFactory.createEmptyBorder(4, 6, 4, 6),
                        "Archived Weekly Cycles",
                        0, 0, FONT_SECTION, ACCENT_GOLD
                )
        ));

        JScrollPane detailScroll = createTitledScrollPane(historyDetailArea, "Selected Week Breakdown");

        historyCenter.add(tableScroll, BorderLayout.CENTER);
        historyCenter.add(detailScroll, BorderLayout.SOUTH);

        JPanel targetsCard = createFormCard("Weekly Pillar Targets");
        GridBagConstraints gbc = baseGbc();

        salahTargetField = createInputField(8);
        fitnessTargetField = createInputField(8);
        studyTargetField = createInputField(8);
        mindsetTargetField = createInputField(8);

        gbc.gridx = 0; gbc.gridy = 0; targetsCard.add(createFieldLabel("Salah (prayers/wk):"), gbc);
        gbc.gridx = 1; targetsCard.add(salahTargetField, gbc);
        gbc.gridx = 2; targetsCard.add(createFieldLabel("Fitness (sessions/wk):"), gbc);
        gbc.gridx = 3; targetsCard.add(fitnessTargetField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; targetsCard.add(createFieldLabel("Study (hrs/wk):"), gbc);
        gbc.gridx = 1; targetsCard.add(studyTargetField, gbc);
        gbc.gridx = 2; targetsCard.add(createFieldLabel("Mindset (habits/wk):"), gbc);
        gbc.gridx = 3; targetsCard.add(mindsetTargetField, gbc);

        JButton saveTargetsBtn = createSolidButton("Save Weekly Targets", ACCENT_GOLD, INK_DARK);
        saveTargetsBtn.addActionListener(e -> {
            try {
                double sT = Double.parseDouble(salahTargetField.getText().trim());
                double fT = Double.parseDouble(fitnessTargetField.getText().trim());
                double stT = Double.parseDouble(studyTargetField.getText().trim());
                double mT = Double.parseDouble(mindsetTargetField.getText().trim());
                runAction(() -> service.updateTargets(sT, fT, stT, mT), "Weekly targets updated.");
            } catch (NumberFormatException ex) {
                showError("Please enter valid numbers for all four weekly targets.");
            }
        });

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 4;
        targetsCard.add(saveTargetsBtn, gbc);

        container.add(historyCenter, BorderLayout.CENTER);
        container.add(targetsCard, BorderLayout.SOUTH);
        return container;
    }

    private void updateSelectedHistoryDetail() {
        if (historyDetailArea == null || historyTable == null) return;
        int row = historyTable.getSelectedRow();
        List<WeeklyRecord> records = service.getHistory();
        if (row < 0 || row >= records.size()) {
            if (records.isEmpty()) {
                historyDetailArea.setText("No archived weeks yet. Use 'Finalize Week & Start Next' at the bottom right to archive Week "
                        + service.getCurrentWeek() + ".");
            } else {
                historyDetailArea.setText(String.format(
                        Locale.ROOT,
                        "Archived Weeks: %d | Average Score: %.1f / 100 | Click a row above for full breakdown.",
                        records.size(),
                        service.getAverageArchivedScore()
                ));
            }
            return;
        }
        historyDetailArea.setText(records.get(row).formatDetailedCardText());
        historyDetailArea.setCaretPosition(0);
    }

    // -------------------------------------------------------------------------
    // Styling Helpers, Actions & View Refresh
    // -------------------------------------------------------------------------

    private JPanel createFormCard(String titleText) {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(BG_SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createTitledBorder(
                                BorderFactory.createEmptyBorder(2, 4, 4, 4),
                                titleText,
                                0, 0, FONT_SECTION, ACCENT_GOLD
                        ),
                        new EmptyBorder(8, 12, 10, 12)
                )
        ));
        return card;
    }

    private JScrollPane createTitledScrollPane(JTextArea area, String title) {
        JScrollPane sp = new JScrollPane(area);
        sp.getViewport().setBackground(BG_SURFACE);
        sp.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                BorderFactory.createTitledBorder(
                        BorderFactory.createEmptyBorder(4, 6, 4, 6),
                        title,
                        0, 0, FONT_BOLD_SM, ACCENT_GOLD
                )
        ));
        return sp;
    }

    private JTextField createInputField(int cols) {
        JTextField field = new JTextField(cols);
        field.setFont(FONT_LABEL);
        field.setBackground(BG_INPUT);
        field.setForeground(TEXT_PRIMARY);
        field.setCaretColor(ACCENT_GOLD);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(5, 8, 5, 8)
        ));
        return field;
    }

    private <E> void styleCombo(JComboBox<E> combo) {
        combo.setFont(FONT_LABEL);
        combo.setBackground(BG_INPUT);
        combo.setForeground(TEXT_PRIMARY);
    }

    private void styleSpinner(JSpinner spinner) {
        spinner.setFont(FONT_LABEL);
        JComponent editor = spinner.getEditor();
        if (editor instanceof JSpinner.DefaultEditor de) {
            de.getTextField().setBackground(BG_INPUT);
            de.getTextField().setForeground(TEXT_PRIMARY);
            de.getTextField().setCaretColor(ACCENT_GOLD);
        }
    }

    private JTextArea createLogArea(int rows) {
        JTextArea area = new JTextArea(rows, 50);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(FONT_MONO);
        area.setBackground(BG_SURFACE);
        area.setForeground(TEXT_PRIMARY);
        area.setBorder(new EmptyBorder(6, 8, 6, 8));
        return area;
    }

    private JProgressBar createProgressBar(Color color) {
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setStringPainted(true);
        bar.setForeground(color);
        bar.setBackground(BG_INPUT);
        bar.setFont(FONT_BOLD_SM);
        bar.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE, 1));
        bar.setPreferredSize(new Dimension(220, 26));
        bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        return bar;
    }

    private JLabel createScoreLabel(Color accent) {
        JLabel lbl = new JLabel("0.0 / 25");
        lbl.setFont(FONT_CARD_SCORE);
        lbl.setForeground(accent);
        return lbl;
    }

    private JLabel createStatusLabel() {
        JLabel lbl = new JLabel("Loading...");
        lbl.setFont(FONT_LABEL);
        lbl.setForeground(TEXT_SECONDARY);
        return lbl;
    }

    private GridBagConstraints baseGbc() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 8, 5, 8);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        return gbc;
    }

    private JLabel createFieldLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(FONT_LABEL);
        lbl.setForeground(TEXT_PRIMARY);
        return lbl;
    }

    private JButton createSolidButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD_SM);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(bg.darker(), 1),
                new EmptyBorder(7, 14, 7, 14)
        ));
        return btn;
    }

    private JButton createGhostButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD_SM);
        btn.setBackground(BG_ELEVATED);
        btn.setForeground(TEXT_PRIMARY);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(7, 14, 7, 14)
        ));
        return btn;
    }

    @FunctionalInterface
    private interface ServiceAction {
        void execute() throws InvalidDataException;
    }

    private void runAction(ServiceAction action, String successMessage) {
        try {
            action.execute();
            refreshAllViews();
            showInfoDialog("Saved", successMessage);
        } catch (InvalidDataException ex) {
            showError(ex.toUserMessage());
        }
    }

    private void showInfoDialog(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Input / Cycle Notice", JOptionPane.WARNING_MESSAGE);
    }

    private void refreshAllViews() {
        weekLabel.setText("Week " + service.getCurrentWeek());
        totalScoreLabel.setText(String.format(Locale.ROOT, "%.1f / 100", service.getTotalScoreOutOf100()));
        rankLabel.setText(service.getOverallRank());
        guidanceArea.setText(service.getPriorityGuidance());
        guidanceArea.setCaretPosition(0);

        SalahPillar salah = service.getSalahPillar();
        FitnessPillar fitness = service.getFitnessPillar();
        StudyPillar study = service.getStudyPillar();
        MindsetPillar mindset = service.getMindsetPillar();

        updatePillarCard(salah, salahBar, salahScoreLabel, salahStatusLabel);
        updatePillarCard(fitness, fitnessBar, fitnessScoreLabel, fitnessStatusLabel);
        updatePillarCard(study, studyBar, studyScoreLabel, studyStatusLabel);
        updatePillarCard(mindset, mindsetBar, mindsetScoreLabel, mindsetStatusLabel);

        // Salah view sync
        boolean[] todayFlags = salah.getTodayPrayers();
        for (int i = 0; i < 5; i++) {
            prayerBoxes[i].setSelected(todayFlags[i]);
        }
        updateSalahLogText(salah);

        // Fitness view sync
        heightCmField.setText(String.format(Locale.ROOT, "%.1f", fitness.getHeightCm()));
        weightKgField.setText(String.format(Locale.ROOT, "%.1f", fitness.getWeightKg()));
        targetWeightKgField.setText(String.format(Locale.ROOT, "%.1f", fitness.getTargetWeightKg()));

        bmiResultLabel.setText(String.format(
                Locale.ROOT,
                "BMI: %.1f (%s) • Healthy: %s",
                fitness.calculateBmi(),
                fitness.getBmiCategory(),
                fitness.getHealthyWeightRangeKg()
        ));

        double delta = fitness.getRemainingWeightToTargetKg();
        String deltaSummary = Math.abs(delta) < 0.1
                ? "At target"
                : (delta > 0
                        ? String.format(Locale.ROOT, "%.1f kg to lose", delta)
                        : String.format(Locale.ROOT, "%.1f kg under target", Math.abs(delta)));
        weightGoalLabel.setText(String.format(
                Locale.ROOT,
                "Target: %.1f kg • %s (%.0f%%)",
                fitness.getTargetWeightKg(),
                deltaSummary,
                fitness.getTargetWeightProgressPercent()
        ));

        hydrationLabel.setText(String.format(
                Locale.ROOT,
                "Water: %d / %d ml",
                fitness.getDailyWaterMl(),
                fitness.getDailyWaterTargetMl()
        ));
        stepsLabel.setText(String.format(
                Locale.ROOT,
                "Steps: %d / %d",
                fitness.getDailySteps(),
                fitness.getDailyStepsTarget()
        ));
        readinessLabel.setText("Readiness: " + fitness.evaluateReadiness().getLabel()
                + " • " + fitness.getTotalLoggedMinutes() + " min • "
                + fitness.getTotalEstimatedCalories() + " kcal");

        reloadTemplateCombo(fitness);
        updateFitnessLogText(fitness);

        // Study view sync
        studyTopicField.setText(study.getFocusTopic());
        updateStudyLogText(study);

        // Mindset view sync
        moodCombo.setSelectedItem(mindset.getMoodRating());
        updateMindsetLogText(mindset);

        // Targets & History sync
        salahTargetField.setText(String.format(Locale.ROOT, "%.0f", salah.getTargetValue()));
        fitnessTargetField.setText(String.format(Locale.ROOT, "%.1f", fitness.getTargetValue()));
        studyTargetField.setText(String.format(Locale.ROOT, "%.1f", study.getTargetValue()));
        mindsetTargetField.setText(String.format(Locale.ROOT, "%.1f", mindset.getTargetValue()));

        historyTableModel.setRowCount(0);
        List<WeeklyRecord> records = service.getHistory();
        for (WeeklyRecord r : records) {
            historyTableModel.addRow(r.toTableRow());
        }
        updateSelectedHistoryDetail();
    }

    private void updateSalahLogText(SalahPillar salah) {
        if (salahLogArea == null || salah == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(salah.getTodayChecklistSummary()).append("\n");
        List<PrayerLogEntry> logs = salah.getPrayerHistory();
        if (!logs.isEmpty()) {
            sb.append("Recent Logs:\n");
            int start = Math.max(0, logs.size() - 4);
            for (int i = logs.size() - 1; i >= start; i--) {
                sb.append("  • ").append(logs.get(i).toCompactSummary()).append("\n");
            }
        }
        salahLogArea.setText(sb.toString());
        salahLogArea.setCaretPosition(0);
    }

    private void updateFitnessLogText(FitnessPillar fitness) {
        if (fitnessLogArea == null || fitness == null) return;
        StringBuilder sb = new StringBuilder();
        List<WorkoutSession> recent = fitness.getSessions();
        if (recent.isEmpty()) {
            sb.append("No detailed sessions logged yet. Log a workout or pick a template above.\n");
        } else {
            sb.append("Recent Sessions:\n");
            int start = Math.max(0, recent.size() - 5);
            for (int i = recent.size() - 1; i >= start; i--) {
                sb.append("  • ").append(recent.get(i).toCompactSummary()).append("\n");
            }
        }

        Map<String, PersonalRecord> prs = fitness.getPersonalRecords();
        if (!prs.isEmpty()) {
            sb.append("\nPersonal Records:\n");
            for (PersonalRecord pr : prs.values()) {
                sb.append(String.format(
                        Locale.ROOT,
                        "  ★ %s: %.1f kg x %d (Est. 1RM %.1f kg)\n",
                        pr.getExerciseName(),
                        pr.getMaxWeightKg(),
                        pr.getRepsAtMaxWeight(),
                        pr.getEstimatedOneRepMaxKg()
                ));
            }
        }
        fitnessLogArea.setText(sb.toString());
        fitnessLogArea.setCaretPosition(0);
    }

    private void updateStudyLogText(StudyPillar study) {
        if (studyLogArea == null || study == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.ROOT,
                "Focus Topic: %s • Today: %.1f / %.1f hrs • Blocks: %d\n",
                study.getFocusTopic(),
                study.getTodayStudyHours(),
                study.getDailyHoursTarget(),
                study.getTotalFocusBlocks()
        ));
        List<StudySessionEntry> recent = study.getSessions();
        if (!recent.isEmpty()) {
            sb.append("Recent Study Sessions:\n");
            int start = Math.max(0, recent.size() - 4);
            for (int i = recent.size() - 1; i >= start; i--) {
                sb.append("  • ").append(recent.get(i).toCompactSummary()).append("\n");
            }
        }
        studyLogArea.setText(sb.toString());
        studyLogArea.setCaretPosition(0);
    }

    private void updateMindsetLogText(MindsetPillar mindset) {
        if (mindsetLogArea == null || mindset == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.ROOT,
                "Current Mood: %d/5 (%s) • Avg Mood: %.1f/5\n",
                mindset.getMoodRating(),
                mindset.getMoodState().getLabel(),
                mindset.getAverageMoodRating()
        ));
        List<MindsetCheckInEntry> recent = mindset.getCheckIns();
        if (!recent.isEmpty()) {
            sb.append("Recent Check-Ins:\n");
            int start = Math.max(0, recent.size() - 4);
            for (int i = recent.size() - 1; i >= start; i--) {
                sb.append("  • ").append(recent.get(i).toCompactSummary()).append("\n");
            }
        }
        mindsetLogArea.setText(sb.toString());
        mindsetLogArea.setCaretPosition(0);
    }

    private void updatePillarCard(Pillar pillar, JProgressBar bar, JLabel scoreLbl, JLabel statusLbl) {
        int pct = (int) Math.round(pillar.getCompletionPercent());
        bar.setValue(Math.max(0, Math.min(100, pct)));
        bar.setString(pct + "%");
        scoreLbl.setText(String.format(Locale.ROOT, "%.1f / 25", pillar.calculateScoreOutOf25()));
        statusLbl.setText(formatConciseCardStatus(pillar));
    }

    private String formatConciseCardStatus(Pillar pillar) {
        if (pillar instanceof FitnessPillar fp) {
            double delta = fp.getRemainingWeightToTargetKg();
            String goalPart = Math.abs(delta) < 0.1
                    ? "At goal"
                    : (delta > 0
                            ? String.format(Locale.ROOT, "%.1f kg to goal", delta)
                            : String.format(Locale.ROOT, "%.1f kg under goal", Math.abs(delta)));
            return String.format(
                    Locale.ROOT,
                    "%.1f / %.1f sessions • BMI %.1f (%s) • %.1f kg • %s",
                    fp.getCurrentValue(),
                    fp.getTargetValue(),
                    fp.calculateBmi(),
                    fp.getBmiCategory(),
                    fp.getWeightKg(),
                    goalPart
            );
        }
        return pillar.getStatusSummary();
    }
}
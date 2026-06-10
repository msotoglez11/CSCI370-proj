import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.List;

// PlayerComparisonPanel is Innovation 2 — Word Comparison.
//
// The user picks two words from dropdown menus (populated from DataStorage)
// and clicks Compare. The panel then shows both words' fields side by side
// in a structured grid, three columns wide: Field name | Word A | Word B.
//
// Short fields like Part of Speech, Syllables, and Pronunciation use simple
// single-line labels. Long fields like Definition, Example, and Etymology
// use scrollable text areas so the full text is always readable even when
// definitions are several sentences long.
//
// If someone tries to compare a word with itself, instead of a popup we just
// show a message in the status label at the bottom.
//
// Only words that have been saved to DataStorage (via the Save button in the
// Search tab) appear in the dropdown menus. The Refresh Dropdowns button
// updates the list without needing to restart.

public class PlayerComparisonPanel extends JPanel {

    // Reference to storage so we can read word records and populate the dropdowns
    private DataStorage storage;

    // The two dropdown menus for selecting which words to compare
    private JComboBox<String> wordABox;
    private JComboBox<String> wordBBox;

    // The comparison grid is rebuilt each time the user clicks Compare
    private JPanel comparisonGrid;

    // Status bar at the bottom
    private JLabel statusLabel;

    // Creates the panel and builds the UI
    public PlayerComparisonPanel(DataStorage storage) {
        this.storage = storage;
        buildUI();
    }

    // Builds the three-zone layout: word selectors at top, comparison grid
    // in the center, status label at the bottom
    private void buildUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // North zone: two dropdown menus plus Compare and Refresh buttons
        JPanel selectorPanel = new JPanel(new GridBagLayout());
        selectorPanel.setBorder(BorderFactory.createTitledBorder("Select Two Words to Compare"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill   = GridBagConstraints.HORIZONTAL;

        // Word A label and dropdown
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        selectorPanel.add(new JLabel("Word A:"), gbc);
        wordABox = new JComboBox<>();
        gbc.gridx = 1; gbc.weightx = 1;
        selectorPanel.add(wordABox, gbc);

        // Word B label and dropdown
        gbc.gridx = 2; gbc.weightx = 0;
        selectorPanel.add(new JLabel("Word B:"), gbc);
        wordBBox = new JComboBox<>();
        gbc.gridx = 3; gbc.weightx = 1;
        selectorPanel.add(wordBBox, gbc);

        // Compare button runs the comparison, Refresh updates the dropdowns
        JButton compareBtn = new JButton("Compare");
        JButton refreshBtn = new JButton("Refresh Dropdowns");
        compareBtn.addActionListener(e -> runComparison());
        refreshBtn.addActionListener(e -> populateDropdowns());
        gbc.gridx = 4; gbc.weightx = 0;
        selectorPanel.add(compareBtn, gbc);
        gbc.gridx = 5;
        selectorPanel.add(refreshBtn, gbc);

        add(selectorPanel, BorderLayout.NORTH);

        // Center zone: the comparison grid — starts as an empty panel with a placeholder
        comparisonGrid = new JPanel();
        comparisonGrid.setLayout(new BoxLayout(comparisonGrid, BoxLayout.Y_AXIS));

        JLabel placeholder = new JLabel(
                "Select two words above and click Compare.", SwingConstants.CENTER);
        placeholder.setFont(new Font("SansSerif", Font.ITALIC, 13));
        placeholder.setForeground(Color.GRAY);
        comparisonGrid.add(placeholder);

        JScrollPane scroll = new JScrollPane(comparisonGrid);
        scroll.setBorder(BorderFactory.createTitledBorder("Side-by-Side Comparison"));
        add(scroll, BorderLayout.CENTER);

        // South zone: status label
        statusLabel = new JLabel("Choose two words from storage to compare their entries.");
        add(statusLabel, BorderLayout.SOUTH);

        // Populate the dropdowns on startup so they're ready immediately
        populateDropdowns();
    }

    // Reads all records from DataStorage and fills both dropdown menus with them.
    // Words are sorted alphabetically. If the same word was previously selected,
    // we try to restore that selection after refreshing.
    public void populateDropdowns() {
        String selectedA = (String) wordABox.getSelectedItem();
        String selectedB = (String) wordBBox.getSelectedItem();

        wordABox.removeAllItems();
        wordBBox.removeAllItems();

        List<WordData> all = storage.getAll();

        if (all.isEmpty()) {
            // Nothing saved yet — show a placeholder message
            wordABox.addItem("(no words saved yet)");
            wordBBox.addItem("(no words saved yet)");
            statusLabel.setText("Save words from the Search tab first to compare them here.");
            return;
        }

        // Sort alphabetically so the list is easy to navigate
        all.sort((a, b) -> a.getWord().compareToIgnoreCase(b.getWord()));

        for (WordData wd : all) {
            // Label shows the display word and the ID in parentheses
            // so we can extract the ID back out when Compare is clicked
            String label = wd.getWord() + "  (" + wd.getWordId() + ")";
            wordABox.addItem(label);
            wordBBox.addItem(label);
        }

        // Restore whatever was previously selected if it still exists
        if (selectedA != null) wordABox.setSelectedItem(selectedA);
        if (selectedB != null) wordBBox.setSelectedItem(selectedB);

        // By default, make Word B the second entry so they're different from the start
        if (wordBBox.getItemCount() > 1 && selectedB == null) {
            wordBBox.setSelectedIndex(1);
        }

        statusLabel.setText(all.size() + " word(s) available for comparison.");
    }

    // Called when the user clicks Compare. Gets the two selected words from storage
    // and builds the comparison grid. If the same word is selected for both,
    // we just show a message in the status label instead of opening a popup.
    private void runComparison() {
        String labelA = (String) wordABox.getSelectedItem();
        String labelB = (String) wordBBox.getSelectedItem();

        // Check that both dropdowns have real words selected (not the placeholder)
        if (labelA == null || labelB == null
                || labelA.startsWith("(") || labelB.startsWith("(")) {
            JOptionPane.showMessageDialog(this,
                    "Please save at least two words to storage before comparing.",
                    "Not Enough Words", JOptionPane.WARNING_MESSAGE);
            return;
        }

        // Same word selected for both — show in status label, no popup
        if (labelA.equals(labelB)) {
            statusLabel.setText("Please select two different words to compare.");
            return;
        }

        // Extract the word IDs from the dropdown labels (the part in parentheses)
        String idA = extractId(labelA);
        String idB = extractId(labelB);

        WordData a = storage.get(idA);
        WordData b = storage.get(idB);

        if (a == null || b == null) {
            JOptionPane.showMessageDialog(this,
                    "Could not retrieve one or both words from storage.\n"
                    + "Try refreshing the dropdowns.",
                    "Lookup Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        buildComparisonGrid(a, b);
        statusLabel.setText("Comparing: \"" + a.getWord()
                + "\"  vs  \"" + b.getWord() + "\"");
    }

    // Clears the current comparison grid and builds a fresh one for the two words.
    // The grid has three columns: Field label | Word A value | Word B value.
    // Short fields (Part of Speech, Syllables, Pronunciation) use single-line JLabels.
    // Long fields (Definition, Example, Etymology) use tall scrollable text areas.
    private void buildComparisonGrid(WordData a, WordData b) {
        comparisonGrid.removeAll();

        // Header row shows the two word names in bold
        comparisonGrid.add(makeRowText("Field", a.getWord(), b.getWord(), true));
        comparisonGrid.add(new JSeparator());

        // Single-line rows for the quick-reference fields
        comparisonGrid.add(makeRowText("Part of Speech", a.getPartOfSpeech(), b.getPartOfSpeech(), false));
        comparisonGrid.add(makeRowText("Syllables",      a.getSyllables(),    b.getSyllables(),    false));
        comparisonGrid.add(makeRowText("Pronunciation",  a.getPronunciation(), b.getPronunciation(), false));

        comparisonGrid.add(new JSeparator());

        // Tall text area rows for the longer content fields
        comparisonGrid.add(makeRowTall("Definition", a.getDefinition(), b.getDefinition(), 4));
        comparisonGrid.add(new JSeparator());
        comparisonGrid.add(makeRowTall("Example",    a.getExample(),    b.getExample(),    3));
        comparisonGrid.add(new JSeparator());
        comparisonGrid.add(makeRowTall("Etymology",  a.getEtymology(),  b.getEtymology(),  4));

        comparisonGrid.add(new JSeparator());
        // Metadata rows at the bottom
        comparisonGrid.add(makeRowText("Added By",  a.getAddedBy(),   b.getAddedBy(),   false));
        comparisonGrid.add(makeRowText("Timestamp", a.getTimestamp(), b.getTimestamp(), false));

        // Force a layout refresh so the new rows appear
        comparisonGrid.revalidate();
        comparisonGrid.repaint();
    }

    // Creates a single-line row with three cells: the field name on the left,
    // then one value for each word. The bold parameter makes the header row bold.
    // The field name cell has a light grey background to visually separate it.
    private JPanel makeRowText(String label, String valA, String valB, boolean bold) {
        JPanel row = new JPanel(new GridLayout(1, 3));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));

        JLabel lblLabel = new JLabel("  " + label, SwingConstants.LEFT);
        JLabel lblA     = new JLabel(valA,          SwingConstants.CENTER);
        JLabel lblB     = new JLabel(valB,          SwingConstants.CENTER);

        // Make the header row bold
        if (bold) {
            Font f = lblLabel.getFont().deriveFont(Font.BOLD);
            lblLabel.setFont(f); lblA.setFont(f); lblB.setFont(f);
        }

        // Make labels opaque so background colors show
        lblLabel.setOpaque(true);
        lblA.setOpaque(true);
        lblB.setOpaque(true);
        lblLabel.setBackground(new Color(240, 240, 240)); // light grey for field names
        lblA.setBackground(Color.WHITE);
        lblB.setBackground(Color.WHITE);

        row.add(lblLabel);
        row.add(lblA);
        row.add(lblB);
        return row;
    }

    // Creates a taller row using JTextAreas instead of JLabels so long text wraps
    // and is fully readable. Each text area is wrapped in a JScrollPane.
    // The rows parameter sets how many lines tall the text area should appear.
    private JPanel makeRowTall(String label, String valA, String valB, int rows) {
        JPanel row = new JPanel(new GridLayout(1, 3, 4, 0));

        // Field name label — grey background, aligned to the top
        JLabel lblLabel = new JLabel("  " + label, SwingConstants.LEFT);
        lblLabel.setOpaque(true);
        lblLabel.setBackground(new Color(240, 240, 240));
        lblLabel.setVerticalAlignment(SwingConstants.TOP);

        // Text areas for the two word values
        JTextArea areaA = makeTextArea(valA, rows);
        JTextArea areaB = makeTextArea(valB, rows);

        row.add(lblLabel);
        row.add(new JScrollPane(areaA));
        row.add(new JScrollPane(areaB));

        // Set a fixed height based on the number of rows so the grid stays consistent
        int height = rows * 18 + 12;
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        row.setPreferredSize(new Dimension(row.getPreferredSize().width, height));

        return row;
    }

    // Helper that creates a non-editable, word-wrapping JTextArea.
    // Used by makeRowTall() for the definition, example, and etymology rows.
    private JTextArea makeTextArea(String text, int rows) {
        JTextArea area = new JTextArea(text == null ? "" : text, rows, 0);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font("SansSerif", Font.PLAIN, 12));
        area.setBackground(Color.WHITE);
        return area;
    }

    // Pulls the word ID out of a dropdown label formatted as "word  (wordId)".
    // We look for the last pair of parentheses and return what's inside.
    // Returns an empty string if the format doesn't match.
    private String extractId(String label) {
        int open  = label.lastIndexOf("(");
        int close = label.lastIndexOf(")");
        if (open == -1 || close == -1 || close <= open) return "";
        return label.substring(open + 1, close).trim();
    }
}

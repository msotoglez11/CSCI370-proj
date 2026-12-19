import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

// OfflineQueryPanel covers Requirement 5 — querying the stored word data without
// needing an internet connection. The user can filter by a time range (from/to
// timestamps) to find words they saved during a specific period.
//
// Results are shown in a scrollable JTable with all the WordData fields as columns.
// Users with USER or ADMIN role also see a Delete button to remove records directly
// from this view (Requirement 4 — delete is logged to the transaction log).
//
// The Show All Records button just dumps everything in storage without filtering,
// which is useful for seeing everything that's been saved.

public class OfflineQueryPanel extends JPanel {

    // Timestamp format must match what's stored in WordData — "yyyy-MM-dd HH:mm:ss"
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Shared state from MainFrame
    private DataStorage    storage;
    private TransactionLog log;
    private User           currentUser;

    // The two time range filter fields
    private JTextField fromField;
    private JTextField toField;

    // The table that shows query results
    private JTable            resultTable;
    private DefaultTableModel tableModel;

    // Status label at the bottom
    private JLabel statusLabel;

    // Creates the panel with the shared state it needs from MainFrame
    public OfflineQueryPanel(DataStorage storage, TransactionLog log, User currentUser) {
        this.storage     = storage;
        this.log         = log;
        this.currentUser = currentUser;
        buildUI();
    }

    // Builds the filter controls at the top and the results table in the center
    private void buildUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Filter panel at the top with time range inputs and action buttons
        JPanel filterPanel = new JPanel(new GridBagLayout());
        filterPanel.setBorder(BorderFactory.createTitledBorder("Query Filters"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.fill   = GridBagConstraints.HORIZONTAL;

        // Row 0: From and To time range fields — two label+field pairs on one row
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        filterPanel.add(new JLabel("From (yyyy-MM-dd HH:mm:ss):"), gbc);
        fromField = new JTextField("2000-01-01 00:00:00", 20); // default to year 2000
        gbc.gridx = 1; gbc.weightx = 1;
        filterPanel.add(fromField, gbc);

        gbc.gridx = 2; gbc.weightx = 0;
        filterPanel.add(new JLabel("To (yyyy-MM-dd HH:mm:ss):"), gbc);
        // Default "to" is right now so the range covers everything saved so far
        toField = new JTextField(LocalDateTime.now().format(FORMATTER), 20);
        gbc.gridx = 3; gbc.weightx = 1;
        filterPanel.add(toField, gbc);

        // Row 1: action buttons centered below the filter fields
        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 4;
        gbc.fill   = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.CENTER;
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 2));

        JButton queryBtn   = new JButton("Run Query");
        JButton showAllBtn = new JButton("Show All Records");
        JButton deleteBtn  = new JButton("Delete Selected Record");

        queryBtn.addActionListener(e -> runQuery());
        showAllBtn.addActionListener(e -> showAll());
        deleteBtn.addActionListener(e -> deleteSelectedRecord());

        // Only show the Delete button to users who have permission to modify storage.
        // Guests see the data but can't delete anything.
        deleteBtn.setVisible(currentUser != null && currentUser.canStoreData());

        btnRow.add(queryBtn);
        btnRow.add(showAllBtn);
        btnRow.add(deleteBtn);
        filterPanel.add(btnRow, gbc);

        add(filterPanel, BorderLayout.NORTH);

        // Results table — one column for each WordData field
        // The table is not editable (isCellEditable always returns false)
        String[] columns = {
            "Word ID", "Word", "Part of Speech", "Syllables",
            "Pronunciation", "Definition", "Example",
            "Etymology", "Added By", "Timestamp"
        };
        tableModel = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        resultTable = new JTable(tableModel);
        resultTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF); // let us scroll horizontally
        resultTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultTable.setRowHeight(22);

        // Set preferred column widths so long fields like Definition get more space
        int[] widths = {90, 110, 100, 80, 110, 200, 180, 160, 80, 145};
        for (int i = 0; i < widths.length && i < resultTable.getColumnCount(); i++) {
            resultTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        // Wrap the table in a scroll pane that shows a horizontal scrollbar when needed
        JScrollPane tableScroll = new JScrollPane(resultTable);
        tableScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        add(tableScroll, BorderLayout.CENTER);

        // Status bar at the bottom shows how many results were found
        statusLabel = new JLabel(
                "Use the filters above and click 'Run Query', or click 'Show All Records'.");
        add(statusLabel, BorderLayout.SOUTH);
    }

    // Runs a time-range query using whatever the user typed in the From/To fields.
    // If the format is wrong, we show an error dialog and stop.
    // The completed query is logged to the transaction log (Requirement 4).
    private void runQuery() {
        String from = fromField.getText().trim();
        String to   = toField.getText().trim();

        List<WordData> results;
        try {
            results = storage.queryByTimeRange(from, to);
        } catch (Exception e) {
            // The user typed something that couldn't be parsed as a timestamp
            JOptionPane.showMessageDialog(this,
                    "Invalid time format.\nPlease use: yyyy-MM-dd HH:mm:ss",
                    "Format Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        populateTable(results);

        // Log the query so the admin can see what searches were run (Requirement 4)
        String user = currentUser != null ? currentUser.getUsername() : "guest";
        log.logTransaction("QUERY",
                "from=" + from + " to=" + to + " results=" + results.size(),
                user);

        statusLabel.setText("Query returned " + results.size() + " record(s).");
    }

    // Just dumps all records in storage into the table with no filtering.
    // Useful when the user wants to see everything that's been saved.
    private void showAll() {
        List<WordData> all = storage.getAll();
        populateTable(all);
        statusLabel.setText("Showing all " + all.size() + " record(s) in storage.");
    }

    // Clears the table and fills it with the given list of records.
    // Each WordData gets turned into one row in the table.
    private void populateTable(List<WordData> data) {
        tableModel.setRowCount(0); // clear existing rows first
        for (WordData wd : data) {
            tableModel.addRow(new Object[]{
                wd.getWordId(),       wd.getWord(),          wd.getPartOfSpeech(),
                wd.getSyllables(),    wd.getPronunciation(),
                wd.getDefinition(),   wd.getExample(),
                wd.getEtymology(),    wd.getAddedBy(),        wd.getTimestamp()
            });
        }
    }

    // Deletes whichever row the user has selected in the table.
    // First asks for confirmation, then removes it from DataStorage and from the
    // table display. The deletion is logged to the transaction log (Requirement 4).
    private void deleteSelectedRecord() {
        int selectedRow = resultTable.getSelectedRow();
        if (selectedRow == -1) {
            // No row is selected — tell the user to click one first
            JOptionPane.showMessageDialog(this,
                    "Please select a row to delete.", "No Selection",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        // Get the word ID and display name from the selected row
        String wordId = (String) tableModel.getValueAt(selectedRow, 0);
        String word   = (String) tableModel.getValueAt(selectedRow, 1);

        // Confirm before deleting — this can't be undone
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete the record for \"" + word + "\"?\nThis cannot be undone.",
                "Confirm Delete", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (confirm == JOptionPane.YES_OPTION) {
            String user = currentUser != null ? currentUser.getUsername() : "unknown";
            boolean ok  = storage.delete(wordId, log, user); // also logs the DELETE
            if (ok) {
                tableModel.removeRow(selectedRow); // remove from table display too
                statusLabel.setText("Deleted: \"" + word + "\"");
            } else {
                JOptionPane.showMessageDialog(this,
                        "Could not delete record — it may have already been removed.",
                        "Delete Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.List;

// AdminPanel is only visible to users with the ADMIN role (Requirement 11).
// It gives the admin four capabilities:
//
//   Load Transaction Log  — reads every entry from transactions.log and displays
//                           it in the text area so the admin can see who did what
//                           and when (Requirement 4).
//
//   Save Storage Now      — manually triggers a save of all WordData records to
//                           storage.txt right now (Requirement 6). Normally storage
//                           is saved automatically on exit, but this lets the admin
//                           force a save mid-session.
//
//   Clear All Storage     — removes every record from the HashMap after asking
//                           the admin to confirm. The transaction log is NOT cleared,
//                           so all the INSERT records are still there if needed.
//
//   User Account Summary  — shows total account count and the current admin's info.
//                           Displayed in the same text area as the transaction log,
//                           not as a popup.
//
// The text area uses a monospaced font so log entries line up in neat columns.
// Non-admin users never even see this tab — it's conditionally added in MainFrame.

public class AdminPanel extends JPanel {

    // Shared state passed in from MainFrame
    private DataStorage    storage;
    private TransactionLog log;
    private UserManager    userManager;
    private User           currentUser;

    // The big monospaced text area in the center — used for both log output
    // and the user summary display
    private JTextArea logArea;
    private JLabel    statusLabel;

    // Creates the admin panel with all four control buttons
    public AdminPanel(DataStorage storage, TransactionLog log,
                      UserManager userManager, User currentUser) {
        this.storage     = storage;
        this.log         = log;
        this.userManager = userManager;
        this.currentUser = currentUser;
        buildUI();
    }

    // Builds the control buttons at the top, the text display area in the center,
    // and the status label at the bottom
    private void buildUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Control buttons — all laid out in a row at the top
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        controlPanel.setBorder(BorderFactory.createTitledBorder("Admin Controls"));

        JButton loadLogBtn      = new JButton("Load Transaction Log");
        JButton saveStorageBtn  = new JButton("Save Storage Now");
        JButton clearStorageBtn = new JButton("Clear All Storage");
        JButton userSummaryBtn  = new JButton("User Account Summary");

        // Tooltips show up when the admin hovers over each button
        loadLogBtn.setToolTipText("Read and display the full transaction log");
        saveStorageBtn.setToolTipText("Force-save all records to storage.txt right now");
        clearStorageBtn.setToolTipText("Remove all records from storage (log is preserved)");
        userSummaryBtn.setToolTipText("Show registered account count and current user info");

        loadLogBtn.addActionListener(e -> loadTransactionLog());
        saveStorageBtn.addActionListener(e -> saveStorage());
        clearStorageBtn.addActionListener(e -> clearStorage());
        userSummaryBtn.addActionListener(e -> showUserSummary());

        controlPanel.add(loadLogBtn);
        controlPanel.add(saveStorageBtn);
        controlPanel.add(clearStorageBtn);
        controlPanel.add(userSummaryBtn);
        add(controlPanel, BorderLayout.NORTH);

        // The main display area — monospaced font so log columns line up neatly
        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        logArea.setText("Click 'Load Transaction Log' to view all recorded transactions.");

        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder(
                "Transaction Log  (Admin read access only — Requirement 4)"));
        add(logScroll, BorderLayout.CENTER);

        // Status bar shows who's logged in and how many records are in storage
        statusLabel = new JLabel(
                "Admin panel  |  Logged in as: " + currentUser.getUsername()
                + "  |  Storage records: " + storage.size());
        add(statusLabel, BorderLayout.SOUTH);
    }

    // Reads every entry from the TransactionLog and displays them in the text area.
    // Starts with a header line showing how many entries there are and where the
    // log file is located. Scrolls back to the top after loading.
    private void loadTransactionLog() {
        List<String> entries = log.readLog();

        if (entries.isEmpty()) {
            logArea.setText("The transaction log is currently empty.\n"
                    + "Log file: " + log.getLogFilePath());
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append("=== Transaction Log — ").append(entries.size())
              .append(" entries  (").append(log.getLogFilePath()).append(") ===\n\n");
            for (String entry : entries) {
                sb.append(entry).append("\n");
            }
            logArea.setText(sb.toString());
            logArea.setCaretPosition(0); // scroll to the top so first entry is visible
        }

        statusLabel.setText("Log loaded — " + entries.size()
                + " entries  |  Storage: " + storage.size() + " records.");
    }

    // Forces an immediate save of all records to storage.txt (Requirement 6).
    // Shows a popup confirming success or failure, and logs the save action.
    private void saveStorage() {
        boolean ok = storage.saveSerialized(Main.STORAGE_FILE);
        if (ok) {
            log.logTransaction("ADMIN_SAVE",
                    "file=" + Main.STORAGE_FILE + " records=" + storage.size(),
                    currentUser.getUsername());
            JOptionPane.showMessageDialog(this,
                    "Storage saved to \"" + Main.STORAGE_FILE + "\".\n"
                    + storage.size() + " records written.",
                    "Saved", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this,
                    "Failed to save storage to \"" + Main.STORAGE_FILE + "\".\n"
                    + "Check that the application has write permission in this directory.",
                    "Save Failed", JOptionPane.ERROR_MESSAGE);
        }
        statusLabel.setText("Storage: " + storage.size() + " records.");
    }

    // Asks for confirmation before clearing all records from storage.
    // The transaction log is preserved so the history is still there.
    // The ADMIN_CLEAR event is logged so we know when this happened and who did it.
    private void clearStorage() {
        int confirm = JOptionPane.showConfirmDialog(this,
                "This will permanently remove ALL " + storage.size()
                + " records from storage.\n"
                + "The transaction log will be preserved.\n\n"
                + "Are you sure?",
                "Confirm Clear", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (confirm == JOptionPane.YES_OPTION) {
            int count = storage.size();
            storage.clear();
            log.logTransaction("ADMIN_CLEAR",
                    "records_removed=" + count,
                    currentUser.getUsername());
            statusLabel.setText("Storage cleared — 0 records remain.");
            JOptionPane.showMessageDialog(this,
                    "All " + count + " records have been removed from storage.",
                    "Storage Cleared", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    // Shows a summary of registered accounts and the current system state.
    // Printed into the text area (not a popup) so it's easy to read.
    // We don't list other users' passwords or detailed info — just the count.
    private void showUserSummary() {
        String summary =
                "=== User & System Summary ===\n\n"
              + "Total registered accounts : " + userManager.getUserCount() + "\n"
              + "Current session user      : " + currentUser.getUsername() + "\n"
              + "Role                      : " + currentUser.getRole() + "\n\n"
              + "Storage records           : " + storage.size() + "\n"
              + "Log file                  : " + log.getLogFilePath() + "\n"
              + "Total log entries         : " + log.getEntryCount();

        logArea.setText(summary);
        logArea.setCaretPosition(0);
        statusLabel.setText("User & system summary loaded.");
    }
}

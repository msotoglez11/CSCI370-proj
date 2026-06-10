import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.*;

// MainFrame is the main application window (Requirement 8). Once the user logs in,
// this is the window they see for the rest of the session. Everything is organized
// into tabs using a JTabbedPane.
//
// Tabs:
//   Tab 1 — Search Wiktionary  (Requirements 1, 2, 3, 4)
//              User types a word, it gets fetched from Wiktionary, parsed,
//              displayed, and optionally saved to storage.
//
//   Tab 2 — Offline Queries    (Requirement 5)
//              Lets the user query stored words by time range without internet.
//              Also has a delete button for removing records from storage.
//
//   Tab 3 — Word History       (Innovation 1)
//              Shows every word the user has looked up this session,
//              newest at the top.
//
//   Tab 4 — Word Comparison    (Innovation 2)
//              Pick any two saved words and see their fields side by side.
//
//   Tab 5 — Admin Panel        (Requirement 4, 6, 11 — ADMIN role only)
//              View the transaction log, save storage, clear storage,
//              and see the user/system summary. Only shown to admins.
//
// When the user closes the window, storage is automatically saved to storage.txt
// before the program exits (Requirement 6). There's also a Log Out button in the
// bottom right that saves and returns to the login screen.

public class MainFrame extends JFrame {

    // These four objects are shared across all panels
    private DataStorage    storage;
    private TransactionLog log;
    private UserManager    userManager;
    private User           currentUser;

    // One panel object for each tab
    private SearchPanel           searchPanel;
    private OfflineQueryPanel     offlinePanel;
    private RecentSearchesPanel   historyPanel;
    private PlayerComparisonPanel comparisonPanel;
    private AdminPanel            adminPanel;

    private JTabbedPane tabbedPane;
    private JLabel      statusBar;

    // Takes the three shared objects from Main plus the logged-in user.
    // If currentUser is null, the person is using guest mode.
    public MainFrame(DataStorage storage, TransactionLog log,
                     UserManager userManager, User currentUser) {
        this.storage     = storage;
        this.log         = log;
        this.userManager = userManager;
        this.currentUser = currentUser;
        buildUI();
    }

    // Builds the entire main window: title bar, all tab panels, status bar,
    // and the logout button
    private void buildUI() {
        // Build the user label shown in the title bar and status bar
        String userLabel = (currentUser != null)
                ? currentUser.getUsername() + " [" + currentUser.getRole() + "]"
                : "Guest";

        setTitle("Dictionary.com Data Management System  —  " + userLabel);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1000, 700);
        setLocationRelativeTo(null); // center on screen

        // When the user closes the window, auto-save storage and log the shutdown
        // before exiting. No popup asking — it just saves and exits.
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                storage.saveSerialized(Main.STORAGE_FILE);
                log.logTransaction("SHUTDOWN",
                        "storage_saved=" + Main.STORAGE_FILE
                        + " records=" + storage.size(),
                        userLabel);
                dispose();
                System.exit(0);
            }
        });

        // Create all the tab panel objects, passing them the shared state they need
        searchPanel     = new SearchPanel(storage, log, currentUser);
        offlinePanel    = new OfflineQueryPanel(storage, log, currentUser);
        historyPanel    = new RecentSearchesPanel();
        comparisonPanel = new PlayerComparisonPanel(storage);

        // Tell SearchPanel where to push history entries after each search
        // so the Word History tab stays up to date (Innovation 1)
        searchPanel.setHistoryCallback(historyPanel);

        // Build the tabbed pane and add each panel as a tab
        tabbedPane = new JTabbedPane();
        tabbedPane.addTab("Search Wiktionary",  searchPanel);
        tabbedPane.addTab("Offline Queries",    offlinePanel);
        tabbedPane.addTab("Word History",       historyPanel);
        tabbedPane.addTab("Word Comparison",    comparisonPanel);

        // Only add the Admin tab if the current user has the ADMIN role
        if (currentUser != null && currentUser.isAdmin()) {
            adminPanel = new AdminPanel(storage, log, userManager, currentUser);
            tabbedPane.addTab("Admin Panel", adminPanel);
        }

        // When the user switches to the Word History tab, refresh the list
        // so any new entries from this session appear. Same for the comparison
        // dropdowns — refresh when that tab is opened so newly saved words show up.
        tabbedPane.addChangeListener(new ChangeListener() {
            @Override
            public void stateChanged(ChangeEvent e) {
                Component selected = tabbedPane.getSelectedComponent();
                if (selected == historyPanel) {
                    historyPanel.refreshList();
                } else if (selected == comparisonPanel) {
                    comparisonPanel.populateDropdowns();
                }
            }
        });

        // Status bar at the bottom showing who's logged in and how many words are stored
        statusBar = new JLabel(
                "  Logged in as: " + userLabel
                + "  |  Words in storage: " + storage.size());
        statusBar.setBorder(BorderFactory.createEtchedBorder());

        // Log Out button — saves storage, logs the event, closes this window,
        // and opens a fresh login screen
        JButton logoutBtn = new JButton("Log Out");
        logoutBtn.addActionListener(e -> {
            storage.saveSerialized(Main.STORAGE_FILE);
            log.logTransaction("LOGOUT", "username=" + userLabel, userLabel);
            dispose();
            LoginGUI loginGUI = new LoginGUI(storage, log, userManager);
            loginGUI.setVisible(true);
        });

        // Put the status bar and logout button together in the south panel
        JPanel southPanel = new JPanel(new BorderLayout());
        southPanel.add(statusBar,  BorderLayout.CENTER);
        southPanel.add(logoutBtn,  BorderLayout.EAST);

        // Add the tabs in the center and the status bar at the bottom
        setLayout(new BorderLayout());
        add(tabbedPane,  BorderLayout.CENTER);
        add(southPanel,  BorderLayout.SOUTH);
    }

    // Updates the status bar text to show the current word count.
    // Called by child panels after a save or delete changes the storage size.
    public void refreshStatusBar() {
        String userLabel = (currentUser != null)
                ? currentUser.getUsername() + " [" + currentUser.getRole() + "]"
                : "Guest";
        statusBar.setText(
                "  Logged in as: " + userLabel
                + "  |  Words in storage: " + storage.size());
    }
}

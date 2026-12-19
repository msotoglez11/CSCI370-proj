import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

// SearchPanel is the main search tab — this is where Requirement 1 and 2 live.
//
// Requirement 1 says the program needs a GUI where the user can type a word and
// submit it to a dictionary website. That's what the search bar and Search button
// do here.
//
// Requirement 2 says the HTML from the site has to be downloaded, stored in a
// temporary file, then parsed. WebFetcher handles the download/file part, and
// DictionaryParser handles the parsing. SearchPanel coordinates both.
//
// The HTTP fetch runs on a background SwingWorker thread so the GUI doesn't
// freeze while waiting for the network response. Once the parse finishes, the
// result is shown in the definition area and the user can save it (Requirement 3).
//
// Every successful lookup also gets logged as a QUERY transaction (Requirement 4)
// and pushed to the Word History panel so the history tab stays up to date.

public class SearchPanel extends JPanel {

    // Shared objects passed in from MainFrame
    private DataStorage    storage;
    private TransactionLog log;
    private User           currentUser;

    // These two handle the network request and HTML parsing
    private WebFetcher       webFetcher;
    private DictionaryParser parser;

    // Reference to the Word History panel — set by MainFrame after construction
    // so we can push entries there after each successful search (Innovation 1)
    private RecentSearchesPanel historyCallback;

    // GUI components for the search bar and results area
    private JTextField searchField;
    private JButton    searchBtn;
    private JLabel     statusLabel;
    private JTextArea  definitionArea;
    private JButton    saveBtn;

    // The most recently parsed word — held here until the user decides to save
    private WordData pendingWordData;

    // Called by MainFrame to wire up the Word History panel callback
    public void setHistoryCallback(RecentSearchesPanel panel) {
        this.historyCallback = panel;
    }

    // Creates the search panel and immediately builds the UI
    public SearchPanel(DataStorage storage, TransactionLog log, User currentUser) {
        this.storage     = storage;
        this.log         = log;
        this.currentUser = currentUser;
        this.webFetcher  = new WebFetcher();
        this.parser      = new DictionaryParser();
        buildUI();
    }

    // Builds the three-zone layout: search bar at top, definition area in the
    // center, and the Save button at the bottom
    private void buildUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // North zone: search bar row and status message below it
        JPanel topPanel = new JPanel(new BorderLayout(5, 4));

        // The search row has a label on the left, the text field in the middle,
        // and the Search button on the right
        JPanel searchRow = new JPanel(new BorderLayout(6, 0));
        searchRow.add(new JLabel("Look up word:"), BorderLayout.WEST);
        searchField = new JTextField();
        searchBtn   = new JButton("Search");
        searchBtn.setPreferredSize(new Dimension(90, 26));
        searchRow.add(searchField, BorderLayout.CENTER);
        searchRow.add(searchBtn,   BorderLayout.EAST);

        // Status label shows what's happening — "Fetching...", error messages, etc.
        statusLabel = new JLabel("Enter a word and press Search to look it up on Wiktionary.");
        statusLabel.setForeground(Color.DARK_GRAY);

        topPanel.add(searchRow,   BorderLayout.CENTER);
        topPanel.add(statusLabel, BorderLayout.SOUTH);
        add(topPanel, BorderLayout.NORTH);

        // Pressing Enter in the search field triggers the same action as the button
        searchField.addActionListener(e -> performSearch(searchField.getText().trim()));
        searchBtn.addActionListener(e -> performSearch(searchField.getText().trim()));

        // Center zone: the big text area where the word entry is displayed
        definitionArea = new JTextArea();
        definitionArea.setEditable(false);
        definitionArea.setFont(new Font("SansSerif", Font.PLAIN, 13));
        definitionArea.setLineWrap(true);
        definitionArea.setWrapStyleWord(true);
        definitionArea.setText("Enter a word above and press Search.");
        JScrollPane defScroll = new JScrollPane(definitionArea);
        defScroll.setBorder(BorderFactory.createTitledBorder("Word Entry"));
        add(defScroll, BorderLayout.CENTER);

        // South zone: Save button, right-aligned, disabled until we have a result
        saveBtn = new JButton("Save Word to Storage");
        saveBtn.setEnabled(false);
        saveBtn.addActionListener(e -> savePendingWord());
        JPanel southPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        southPanel.add(saveBtn);
        add(southPanel, BorderLayout.SOUTH);
    }

    // This is the main search method — called when the user presses Search or Enter.
    // The network request runs on a SwingWorker background thread (doInBackground)
    // so the UI doesn't freeze while waiting. When it finishes, done() runs on
    // the event thread to update the display.
    public void performSearch(String query) {
        if (query == null || query.isEmpty()) {
            statusLabel.setText("Please enter a word.");
            return;
        }

        // Update the status label and disable the button while fetching
        statusLabel.setText("Looking up \"" + query + "\" on Wiktionary ...");
        searchBtn.setEnabled(false);
        definitionArea.setText("Fetching ...");
        saveBtn.setEnabled(false);
        pendingWordData = null;

        SwingWorker<WordData, Void> worker = new SwingWorker<>() {
            @Override
            protected WordData doInBackground() {
                // This part runs on a background thread — builds the URL,
                // downloads the HTML, and parses it
                String url  = webFetcher.buildSearchUrl(query);
                String html = webFetcher.fetchPage(url);
                if (html == null) return null;

                // Check if the page actually has an English section
                if (!parser.isValidWordPage(html)) {
                    return null;
                }

                String addedBy  = currentUser != null ? currentUser.getUsername() : "guest";
                String finalUrl = webFetcher.getLastFetchedUrl();
                // Parse the HTML into a WordData object and return it
                return parser.parseWordPage(html, finalUrl.isEmpty() ? url : finalUrl, addedBy);
            }

            @Override
            protected void done() {
                // This part runs back on the event thread after the background is done
                searchBtn.setEnabled(true);
                try {
                    WordData wd = get();
                    if (wd != null) {
                        pendingWordData = wd;
                        displayWordData(wd);
                        statusLabel.setText("Found: \"" + wd.getWord() + "\"  ["
                                + wd.getPartOfSpeech() + "]");

                        // Push this word to the Word History tab (Innovation 1)
                        if (historyCallback != null) {
                            historyCallback.addHistoryEntry(
                                    wd.getWord(), wd.getDictionaryUrl(),
                                    wd.getTimestamp(), wd.getPartOfSpeech());
                        }

                        if (currentUser != null && currentUser.canStoreData()) {
                            // Enable the Save button for users who have permission
                            saveBtn.setEnabled(true);
                        } else {
                            // Guest users see a note explaining they can't save
                            definitionArea.append(
                                    "\n\n[Log in as USER or ADMIN to save this word to storage.]");
                        }

                        // Log the query regardless of whether the user saves (Requirement 4)
                        log.logTransaction("QUERY",
                                "source=Wiktionary word=" + wd.getWord(),
                                currentUser != null ? currentUser.getUsername() : "guest");

                    } else {
                        // Word wasn't found on Wiktionary
                        statusLabel.setText("\"" + query + "\" not found on Wiktionary.");
                        definitionArea.setText("Word not found. Please check the spelling and try again.");
                    }
                } catch (InterruptedException | ExecutionException ex) {
                    statusLabel.setText("Error: " + ex.getMessage());
                    definitionArea.setText("A network error occurred. Please try again.");
                } finally {
                    // Always clean up the temp file regardless of success or failure
                    webFetcher.cleanupTempFile();
                }
            }
        };
        worker.execute();
    }

    // Formats the WordData object into a readable text block and shows it in the
    // definition area. Each field gets its own labeled section. We skip etymology
    // and example if they came back as "N/A" to keep the display clean.
    private void displayWordData(WordData wd) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ").append(wd.getWord()).append(" ===\n\n");

        // Show the quick-reference fields at the top
        if (!wd.getSyllables().isEmpty())
            sb.append(String.format("%-18s %s%n", "Syllables:",      wd.getSyllables()));
        if (!wd.getPronunciation().isEmpty())
            sb.append(String.format("%-18s %s%n", "Pronunciation:",  wd.getPronunciation()));
        if (!wd.getPartOfSpeech().isEmpty())
            sb.append(String.format("%-18s %s%n", "Part of Speech:", wd.getPartOfSpeech()));

        sb.append("\n--- Definition ---\n");
        sb.append(wd.getDefinition().isEmpty() ? "(not available)" : wd.getDefinition());

        // Only show example and etymology sections if the parser found something
        if (!wd.getExample().isEmpty() && !wd.getExample().equals("N/A")) {
            sb.append("\n\n--- Example ---\n");
            sb.append(wd.getExample());
        }

        if (!wd.getEtymology().isEmpty() && !wd.getEtymology().equals("N/A")) {
            sb.append("\n\n--- Etymology / Origin ---\n");
            sb.append(wd.getEtymology());
        }

        // Footer shows where the data came from and when it was fetched
        sb.append("\n\n--------------------------\n");
        sb.append("Source  : ").append(wd.getDictionaryUrl()).append("\n");
        sb.append("Fetched : ").append(wd.getTimestamp()).append("\n");

        definitionArea.setText(sb.toString());
        definitionArea.setCaretPosition(0); // scroll to the top
    }

    // Saves or updates the pending word in DataStorage when the user clicks Save.
    // If the word already exists (same wordId), it uses modify() to update it.
    // If it's new, it uses insert(). Both are logged (Requirement 4).
    // A short pop-up tells the user whether it succeeded.
    private void savePendingWord() {
        if (pendingWordData == null) return;
        String username = currentUser.getUsername();

        if (storage.contains(pendingWordData.getWordId())) {
            // Word already exists — update it
            boolean ok = storage.modify(pendingWordData, log, username);
            JOptionPane.showMessageDialog(this,
                    ok ? "Word entry updated in storage."
                       : "Update failed — record not found.",
                    ok ? "Updated" : "Error",
                    ok ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
        } else {
            // New word — insert it
            boolean ok = storage.insert(pendingWordData, log, username);
            JOptionPane.showMessageDialog(this,
                    ok ? "Word entry saved to storage!"
                       : "Insert failed (record may already exist).",
                    ok ? "Saved" : "Error",
                    ok ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
        }
        saveBtn.setEnabled(false); // disable after saving so user can't double-save
    }
}

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

// RecentSearchesPanel is Innovation 1 — Word Search History.
//
// Every time the user successfully looks up a word in the Search tab,
// SearchPanel calls addHistoryEntry() on this panel, which adds the word
// to an in-memory list. The list shows newest entries at the top.
//
// This history is only for the current session — it's not saved to disk
// anywhere. It's more like browser history than DataStorage. If you look
// up the same word twice, it just moves to the top instead of appearing
// twice (no duplicates).
//
// The history is capped at 30 entries. There's a Refresh button and a
// Clear History button in the bottom right.

public class RecentSearchesPanel extends JPanel {

    // One HistoryEntry stores the minimal info we need to display a history row
    public static class HistoryEntry {
        public String word;         // display form of the word
        public String url;          // Wiktionary URL that was fetched
        public String viewedAt;     // timestamp from when the word was looked up
        public String partOfSpeech; // e.g. "noun", "adjective"

        // Creates a new history entry with all four fields
        public HistoryEntry(String word, String url,
                            String viewedAt, String partOfSpeech) {
            this.word        = word;
            this.url         = url;
            this.viewedAt    = viewedAt;
            this.partOfSpeech = partOfSpeech;
        }

        // This toString is used by the custom cell renderer below
        @Override
        public String toString() {
            return word + "  [" + partOfSpeech + "]  —  viewed at " + viewedAt;
        }
    }

    // The in-memory list of entries — newest is at index 0
    private List<HistoryEntry> history;

    // Swing list model and list component for displaying the history
    private DefaultListModel<HistoryEntry> listModel;
    private JList<HistoryEntry>            historyList;
    private JLabel                         infoLabel;

    // Creates the panel and initializes the empty history list
    public RecentSearchesPanel() {
        this.history = new ArrayList<>();
        buildUI();
    }

    // Called by SearchPanel after each successful word fetch.
    // Adds the new entry to the front of the list. If this exact URL is already
    // in the history, the old entry is removed first so there are no duplicates.
    // The list is trimmed to 30 entries max.
    public void addHistoryEntry(String word, String url,
                                String viewedAt, String partOfSpeech) {
        // Remove the existing entry for this URL if there is one
        history.removeIf(e -> e.url.equals(url));

        // Add the new entry at the top (index 0 = newest)
        history.add(0, new HistoryEntry(word, url, viewedAt, partOfSpeech));

        // Trim to 30 entries
        if (history.size() > 30) history.remove(history.size() - 1);

        refreshList(); // update the display immediately
    }

    // Builds the layout: info label at top, scrollable list in center,
    // Refresh and Clear buttons at the bottom
    private void buildUI() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Info label that updates to show how many words are in history
        infoLabel = new JLabel("Words you have looked up this session:");
        infoLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        add(infoLabel, BorderLayout.NORTH);

        // The JList uses a custom cell renderer so each row shows the
        // index number, word, part of speech, and timestamp
        listModel   = new DefaultListModel<>();
        historyList = new JList<>(listModel);
        historyList.setFont(new Font("SansSerif", Font.PLAIN, 12));
        historyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historyList.setFixedCellHeight(28);

        // Custom renderer formats each row as: "1.  ephemeral  [adjective]  —  viewed: 2026-05-12 ..."
        historyList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(
                        list, value, index, isSelected, cellHasFocus);
                if (value instanceof HistoryEntry) {
                    HistoryEntry e = (HistoryEntry) value;
                    setText((index + 1) + ".  " + e.word
                            + "  [" + e.partOfSpeech + "]"
                            + "  —  viewed: " + e.viewedAt);
                }
                return this;
            }
        });

        JScrollPane scroll = new JScrollPane(historyList);
        scroll.setBorder(BorderFactory.createTitledBorder("Words Looked Up This Session"));
        add(scroll, BorderLayout.CENTER);

        // Refresh and Clear buttons at the bottom right
        JButton refreshBtn = new JButton("Refresh");
        JButton clearBtn   = new JButton("Clear History");
        refreshBtn.addActionListener(e -> refreshList());
        clearBtn.addActionListener(e -> clearHistory());

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        btnPanel.add(refreshBtn);
        btnPanel.add(clearBtn);
        add(btnPanel, BorderLayout.SOUTH);

        refreshList(); // show the initial empty state
    }

    // Clears the JList model and repopulates it from the current history list.
    // If the history is empty, shows a placeholder message so the panel
    // doesn't look broken. Also updates the info label with the count.
    public void refreshList() {
        listModel.clear();
        if (history.isEmpty()) {
            // Show a placeholder so the user knows nothing has been searched yet
            listModel.addElement(new HistoryEntry(
                    "(no words viewed yet — search for one in the Search tab)",
                    "", "", ""));
            infoLabel.setText("Word Search History — no entries yet.");
        } else {
            for (HistoryEntry e : history) {
                listModel.addElement(e);
            }
            infoLabel.setText("Word Search History — "
                    + history.size() + " word(s) looked up this session:");
        }
    }

    // Asks for confirmation then wipes the history list and refreshes the display
    private void clearHistory() {
        if (history.isEmpty()) return;
        int ans = JOptionPane.showConfirmDialog(this,
                "Clear all word view history for this session?",
                "Confirm Clear", JOptionPane.YES_NO_OPTION);
        if (ans == JOptionPane.YES_OPTION) {
            history.clear();
            refreshList();
        }
    }
}

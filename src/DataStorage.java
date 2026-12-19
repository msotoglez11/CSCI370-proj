import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.nio.charset.StandardCharsets;

// DataStorage is the core data structure for the whole application (Requirement 3).
// It wraps a HashMap that maps each word's ID (lowercase string) to a WordData object.
// A HashMap is used because Requirement 3 asks for a hash-based storage structure —
// it gives fast O(1) insert, delete, and lookup on average.
//
// Every operation that changes the data (insert, delete, modify) also writes an
// entry to the TransactionLog so there's a full audit trail (Requirement 4).
//
// Persistence works through two methods: saveSerialized() writes all the records
// to a plain-text pipe-delimited file (storage.txt), and loadSerialized() reads
// them back at startup. This satisfies Requirement 6 — data survives between runs.
//
// The class also supports querying stored data without going online. Right now the
// Offline Queries panel uses queryByTimeRange() to filter by when words were saved,
// which covers Requirement 5.

public class DataStorage {

    // This formatter is used when comparing timestamps in the time-range query
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // The actual hash map — lowercase word is the key, WordData is the value
    private HashMap<String, WordData> storageMap;

    // Just creates an empty HashMap to start with
    public DataStorage() {
        this.storageMap = new HashMap<>();
    }

    // INSERT - Requirement 3 and 4
    // Adds a new word record to the map. If the word ID already exists,
    // it refuses to insert because we don't want silent overwrites.
    // The caller should use modify() if they want to update an existing entry.
    public boolean insert(WordData data, TransactionLog log, String user) {
        if (data == null || data.getWordId() == null || data.getWordId().isEmpty()) {
            return false;
        }
        if (storageMap.containsKey(data.getWordId())) {
            return false; // already exists — tell the caller so they can decide what to do
        }
        storageMap.put(data.getWordId(), data);
        // Log every insert so the admin can see who saved what and when (Requirement 4)
        if (log != null) {
            log.logTransaction("INSERT",
                    "wordId=" + data.getWordId() + " word=" + data.getWord(),
                    user);
        }
        return true;
    }

    // DELETE - Requirement 4
    // Removes a record by its word ID. Returns false if the word wasn't found.
    // The deletion is logged before returning (Requirement 4).
    public boolean delete(String wordId, TransactionLog log, String user) {
        if (!storageMap.containsKey(wordId)) return false;
        WordData removed = storageMap.remove(wordId);
        if (log != null) {
            log.logTransaction("DELETE",
                    "wordId=" + wordId + " word=" + removed.getWord(),
                    user);
        }
        return true;
    }

    // MODIFY - Requirement 4
    // Replaces an existing record with a new version of the same word.
    // The word ID must already exist in the map — if it doesn't, returns false.
    public boolean modify(WordData data, TransactionLog log, String user) {
        if (data == null || !storageMap.containsKey(data.getWordId())) return false;
        storageMap.put(data.getWordId(), data);
        if (log != null) {
            log.logTransaction("MODIFY",
                    "wordId=" + data.getWordId() + " word=" + data.getWord(),
                    user);
        }
        return true;
    }

    // RETRIEVE - Requirement 5
    // Gets a single record by its word ID. Returns null if not found.
    public WordData get(String wordId) {
        return storageMap.get(wordId);
    }

    // Returns every record in storage as a list — used by Show All and the comparison panel
    public List<WordData> getAll() {
        return new ArrayList<>(storageMap.values());
    }

    // How many records are currently stored — shown in the status bar
    public int size() {
        return storageMap.size();
    }

    // Used by SearchPanel to check if a word already exists before deciding
    // whether to insert or modify
    public boolean contains(String wordId) {
        return storageMap.containsKey(wordId);
    }

    // OFFLINE QUERIES - Requirement 5
    // Returns every record whose timestamp falls between the two given times.
    // Both from and to are inclusive. The timestamps must be in the format
    // "yyyy-MM-dd HH:mm:ss" or the parse will throw and we return an empty list.
    public List<WordData> queryByTimeRange(String from, String to) {
        List<WordData> results = new ArrayList<>();
        LocalDateTime fromDT  = LocalDateTime.parse(from, FORMATTER);
        LocalDateTime toDT    = LocalDateTime.parse(to, FORMATTER);

        for (WordData wd : storageMap.values()) {
            try {
                LocalDateTime recordDT = LocalDateTime.parse(wd.getTimestamp(), FORMATTER);
                if (!recordDT.isBefore(fromDT) && !recordDT.isAfter(toDT)) {
                    results.add(wd);
                }
            } catch (Exception ignore) { }
        }
        return results;
    }

    // Case-insensitive partial match on the word field
    // Not used in the current UI but kept for Requirement 5 completeness
    public List<WordData> searchByWord(String query) {
        List<WordData> results = new ArrayList<>();
        if (query == null || query.isEmpty()) return results;
        String lower = query.toLowerCase();
        for (WordData wd : storageMap.values()) {
            if (wd.getWord().toLowerCase().contains(lower)) {
                results.add(wd);
            }
        }
        return results;
    }

    // Case-insensitive partial match on the part of speech field
    // Also kept for completeness — not wired to the UI right now
    public List<WordData> searchByPartOfSpeech(String pos) {
        List<WordData> results = new ArrayList<>();
        if (pos == null || pos.isEmpty()) return results;
        String lower = pos.toLowerCase();
        for (WordData wd : storageMap.values()) {
            if (wd.getPartOfSpeech().toLowerCase().contains(lower)) {
                results.add(wd);
            }
        }
        return results;
    }

    // PERSISTENCE - Requirement 6
    // Writes every record to a human-readable plain text file.
    // Each line is one word in pipe-delimited format. Lines starting with #
    // are comment headers so anyone opening the file knows what they're looking at.
    public boolean saveSerialized(String filepath) {
        try (BufferedWriter bw = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(filepath), StandardCharsets.UTF_8))) {
            bw.write("# Dictionary Data Management System — storage file");
            bw.newLine();
            bw.write("# Format: wordId|word|partOfSpeech|syllables|pronunciation|definition|example|etymology|dictionaryUrl|addedBy|timestamp");
            bw.newLine();
            for (WordData wd : storageMap.values()) {
                bw.write(wd.toCSV());
                bw.newLine();
            }
            return true;
        } catch (IOException e) {
            System.err.println("DataStorage.saveSerialized: " + e.getMessage());
            return false;
        }
    }

    // Reads back all the records from storage.txt at startup.
    // Skips comment lines (starting with #) and blank lines.
    // Returns true if the file existed and was read, false if the file isn't there yet.
    public boolean loadSerialized(String filepath) {
        File f = new File(filepath);
        if (!f.exists()) return false;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(filepath), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                WordData wd = WordData.fromCSV(line);
                if (wd != null) storageMap.put(wd.getWordId(), wd);
            }
            return true;
        } catch (IOException e) {
            System.err.println("DataStorage.loadSerialized: " + e.getMessage());
            return false;
        }
    }

    // This is used when the --load flag is passed on the command line.
    // It reads words from a pipe-delimited file the user provides and logs
    // each INSERT so the transaction log reflects the initial load (Requirement 3).
    public int loadFromTextFile(String filepath, TransactionLog log) {
        int count = 0;
        try (BufferedReader br = new BufferedReader(new FileReader(filepath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                WordData wd = WordData.fromCSV(line);
                if (wd != null) {
                    storageMap.put(wd.getWordId(), wd);
                    if (log != null) {
                        log.logTransaction("INSERT",
                                "wordId=" + wd.getWordId()
                                + " word=" + wd.getWord() + " [from file]",
                                "SYSTEM");
                    }
                    count++;
                }
            }
        } catch (IOException e) {
            System.err.println("DataStorage.loadFromTextFile: " + e.getMessage());
        }
        return count;
    }

    // Wipes everything from the map — used by the admin Clear Storage button
    public void clear() {
        storageMap.clear();
    }
}

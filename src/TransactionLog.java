import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

// TransactionLog is responsible for Requirement 4 — every action the system takes
// gets written to a plain text file called transactions.log. This includes things
// like when someone logs in, when a word is saved, when a word is deleted, when
// a query is run, and when the admin saves or clears storage.
//
// The log also supports Requirement 6 — if the program crashes, the log file
// still has every INSERT recorded, so an admin could theoretically rebuild the
// storage by replaying those entries.
//
// Only the admin role can view the log in the GUI (AdminPanel), but every user
// and even guests generate entries without knowing about it.
//
// Log entry format:
//   [yyyy-MM-dd HH:mm:ss] | TRANSACTION_TYPE | key=value params | username
//
// Example entries:
//   [2026-05-12 13:41:59] | LOGIN        | username=admin | admin
//   [2026-05-12 15:12:11] | INSERT       | wordId=food word=food | miguel
//   [2026-05-12 15:30:46] | QUERY        | from=2000-01-01 to=2026-05-12 | miguel

public class TransactionLog {

    // Timestamp format used for every log entry
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Path to the log file — set once in the constructor and never changed
    private String logFilePath;

    // Takes the path where the log file should be written.
    // The file gets created automatically the first time we write to it.
    public TransactionLog(String logFilePath) {
        this.logFilePath = logFilePath;
    }

    // Appends one log entry to the file. The entry is formatted as:
    //   [timestamp] | TRANSACTION_TYPE | params | user
    //
    // We open in append mode every time so existing entries are never overwritten.
    // Closing the writer after each write means the file is always flushed to disk,
    // which protects us if the program crashes mid-session (supports Requirement 6).
    //
    // The transactionType is padded to 12 characters so the columns line up
    // neatly when someone reads the log file in a text editor.
    public void logTransaction(String transactionType, String params, String user) {
        String timestamp = LocalDateTime.now().format(FORMATTER);
        String entry = "[" + timestamp + "] | "
                + String.format("%-12s", transactionType) + " | "
                + params + " | " + user;

        try (BufferedWriter writer =
                     new BufferedWriter(new FileWriter(logFilePath, true))) {
            writer.write(entry);
            writer.newLine();
        } catch (IOException e) {
            System.err.println("TransactionLog.logTransaction: " + e.getMessage());
        }
    }

    // Reads every entry from the log file and returns them as a list of strings,
    // oldest first. Blank lines are skipped.
    //
    // This method doesn't check whether the caller is an admin — that restriction
    // is enforced by AdminPanel before calling this. The method itself just reads.
    public List<String> readLog() {
        List<String> entries = new ArrayList<>();
        File logFile = new File(logFilePath);
        if (!logFile.exists()) return entries;

        try (BufferedReader reader =
                     new BufferedReader(new FileReader(logFilePath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    entries.add(line);
                }
            }
        } catch (IOException e) {
            System.err.println("TransactionLog.readLog: " + e.getMessage());
        }
        return entries;
    }

    // Returns the file path of the log — used in the Admin panel's status messages
    public String getLogFilePath() {
        return logFilePath;
    }

    // Returns the total count of log entries by reading the file and counting lines.
    // Used in the admin User Summary display. Don't call this constantly since it
    // reads the whole file each time.
    public int getEntryCount() {
        return readLog().size();
    }
}

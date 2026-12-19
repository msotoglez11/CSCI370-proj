import javax.swing.SwingUtilities;

// This is the entry point for the whole application. It handles command-line
// arguments, sets up the three core objects the app needs, and then launches
// the login window on the Swing event thread. Everything starts here.
//
// Requirement 7 says the program needs to support command-line arguments.
// I handle three: --empty to start with no data, --load to pre-load a text
// file of words, and --help to print usage info.
//
// How to compile and run:
//   javac *.java
//   java Main                    (loads storage.txt if it exists)
//   java Main --empty            (ignores any saved data, starts fresh)
//   java Main --load mywords.txt (pre-loads words from a pipe-delimited file)
//   java Main --help             (prints usage and exits)

public class Main {

    // File paths used across the whole application. Defined here so if I ever
    // need to change a filename I only have to change it in one place.

    // Where word records are saved between sessions (plain text, pipe-delimited)
    public static final String STORAGE_FILE = "storage.txt";

    // The transaction log — every action gets appended here
    public static final String LOG_FILE = "transactions.log";

    // Where user accounts are stored (plain text, pipe-delimited)
    public static final String USER_FILE = "users.txt";

    public static void main(String[] args) {

        // These flags control how storage is loaded at startup
        boolean startEmpty = false;
        String  loadFile   = null;

        // Walk through whatever arguments were passed and set the flags
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--empty":
                    // User wants to ignore any saved data and start fresh
                    startEmpty = true;
                    break;

                case "--load":
                    // User wants to pre-load words from a text file
                    if (i + 1 < args.length) {
                        loadFile = args[i + 1];
                        i++; // skip the next argument since it is the filename
                    } else {
                        System.err.println("Error: --load requires a filename argument.");
                        System.exit(1);
                    }
                    break;

                case "--help":
                    // Print usage info and exit without launching the GUI
                    printHelp();
                    return;

                default:
                    System.err.println("Unknown argument: " + args[i]);
                    printHelp();
                    System.exit(1);
            }
        }

        // Create the three objects that get shared across the whole application.
        // These get passed into every panel and window that needs them.
        TransactionLog transactionLog = new TransactionLog(LOG_FILE);
        DataStorage    dataStorage    = new DataStorage();
        UserManager    userManager    = new UserManager(USER_FILE);

        // Now load the actual storage data depending on which mode was chosen
        if (startEmpty) {
            // --empty flag: just log the startup and leave storage empty
            System.out.println("Main: starting with empty storage (--empty flag set).");
            transactionLog.logTransaction("STARTUP", "mode=empty", "SYSTEM");

        } else if (loadFile != null) {
            // --load flag: read words from a pipe-delimited text file
            System.out.println("Main: loading initial data from file: " + loadFile);
            int loaded = dataStorage.loadFromTextFile(loadFile, transactionLog);
            System.out.println("Main: loaded " + loaded + " record(s) from " + loadFile);
            transactionLog.logTransaction("STARTUP",
                    "mode=file file=" + loadFile + " records=" + loaded, "SYSTEM");

        } else {
            // Default mode: try to restore from the last saved storage.txt
            boolean restored = dataStorage.loadSerialized(STORAGE_FILE);
            if (restored) {
                System.out.println("Main: restored " + dataStorage.size()
                        + " record(s) from " + STORAGE_FILE);
                transactionLog.logTransaction("STARTUP",
                        "mode=serialized records=" + dataStorage.size(), "SYSTEM");
            } else {
                System.out.println("Main: no existing storage found — starting fresh.");
                transactionLog.logTransaction("STARTUP", "mode=fresh", "SYSTEM");
            }
        }

        // Load user accounts. If users.txt does not exist yet, a default
        // admin account is created with a random password printed to the console
        userManager.loadUsers();

        // Keep final references so they can be used inside the lambda below
        final DataStorage    finalStorage     = dataStorage;
        final TransactionLog finalLog         = transactionLog;
        final UserManager    finalUserManager = userManager;

        // Launch the GUI on the Swing Event Dispatch Thread as required by Swing
        SwingUtilities.invokeLater(() -> {
            try {
                // Use the system look and feel so it matches the user's OS
                javax.swing.UIManager.setLookAndFeel(
                        javax.swing.UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignore) {
                // If it fails, Swing's default look and feel is fine
            }

            // Show the login window first — the main app opens after login
            LoginGUI loginGUI = new LoginGUI(finalStorage, finalLog, finalUserManager);
            loginGUI.setVisible(true);
        });
    }

    // Prints usage instructions to the console. Called when --help is passed
    // or when an unknown argument is given.
    private static void printHelp() {
        System.out.println();
        System.out.println("Dictionary Data Management System");
        System.out.println("==================================");
        System.out.println();
        System.out.println("Usage:");
        System.out.println("  java Main                    Load from storage.txt (default)");
        System.out.println("  java Main --empty            Start with empty storage");
        System.out.println("  java Main --load <file>      Load initial records from pipe-delimited file");
        System.out.println("  java Main --help             Show this help message");
        System.out.println();
        System.out.println("Data file format (one word per line, 11 pipe-separated fields):");
        System.out.println("  wordId|word|partOfSpeech|syllables|pronunciation|");
        System.out.println("  definition|example|etymology|dictionaryUrl|addedBy|timestamp");
        System.out.println();
        System.out.println("Lines beginning with '#' are treated as comments and skipped.");
        System.out.println();
        System.out.println("Default account:");
        System.out.println("  On first launch an 'admin' account is created and its password is printed to the console.");
        System.out.println();
    }
}

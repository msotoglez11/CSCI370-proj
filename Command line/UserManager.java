import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

// UserManager handles everything related to user accounts (Requirement 11):
// loading them from users.txt at startup, saving them when a new account is
// registered, checking credentials on login, and creating the default admin
// account if no user file exists yet.
//
// Internally it uses a HashMap<String, User> keyed on lowercase usernames.
// Using a HashMap means username lookups are fast — the same reason we use
// one for DataStorage.
//
// Accounts are saved in a plain text file called users.txt. Each line has
// three pipe-separated fields:
//   username|password|role
//
// Passwords are stored as plain text. There's no hashing going on here.
//
// When the application starts for the very first time (no users.txt exists),
// a default admin account is created automatically:
//   Username: admin   Password: admin123   Role: ADMIN

public class UserManager {

    // In-memory map of lowercase username -> User object
    private HashMap<String, User> users;

    // Path to the user accounts file on disk
    private String userFilePath;

    // Creates a UserManager pointed at the given file.
    // loadUsers() must be called after this to actually populate the map.
    public UserManager(String userFilePath) {
        this.userFilePath = userFilePath;
        this.users        = new HashMap<>();
    }

    // Reads user accounts from the file into the in-memory map.
    // Each non-comment line has three fields: username|password|role
    // If the file doesn't exist or can't be read, we fall back to creating
    // a default admin account so the program is always usable on first launch.
    public void loadUsers() {
        File f = new File(userFilePath);
        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(userFilePath), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    // Skip comment lines and blank lines
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] parts = line.split("\\|", -1);
                    // Need at least 3 fields to make a valid User
                    if (parts.length < 3) continue;
                    String username     = parts[0].trim();
                    String passwordHash = parts[1].trim();
                    User.Role role      = User.Role.valueOf(parts[2].trim());
                    users.put(username, new User(username, passwordHash, role));
                }
                System.out.println("UserManager: loaded " + users.size() + " account(s).");
                return;
            } catch (Exception e) {
                System.err.println("UserManager.loadUsers: " + e.getMessage());
            }
        }
        // File didn't exist or failed to read — create the default admin
        createDefaultAdmin();
    }

    // Writes all accounts back to the file. Called automatically after register()
    // and after createDefaultAdmin() so changes are always persisted immediately.
    // The comment header at the top explains the file format for anyone opening it.
    public void saveUsers() {
        try (BufferedWriter bw = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(userFilePath), StandardCharsets.UTF_8))) {
            bw.write("# Dictionary Data Management System — user accounts");
            bw.newLine();
            bw.write("# Format: username|password|role");
            bw.newLine();
            for (User u : users.values()) {
                // Write three fields: username, password (plain text), role
                bw.write(u.getUsername() + "|"
                        + u.getPasswordHash() + "|"
                        + u.getRole());
                bw.newLine();
            }
        } catch (IOException e) {
            System.err.println("UserManager.saveUsers: " + e.getMessage());
        }
    }

    // Creates the built-in default admin account and saves it to disk.
    // Only called when there's no existing users.txt file.
    private void createDefaultAdmin() {
        User admin = new User("admin", "admin123", User.Role.ADMIN);
        users.put("admin", admin);
        saveUsers();
        System.out.println("UserManager: created default admin (username=admin password=admin123).");
    }

    // REGISTRATION
    // Creates a new user account and saves it. Usernames are stored lowercase
    // so "Miguel" and "miguel" are the same account. Returns false if the
    // username is already taken or if either field is blank.
    public boolean register(String username, String password, User.Role role) {
        if (username == null || username.trim().isEmpty()) return false;
        if (password == null || password.isEmpty()) return false;

        String key = username.trim().toLowerCase();
        if (users.containsKey(key)) return false; // username already taken

        User newUser = new User(key, password, role);
        users.put(key, newUser);
        saveUsers(); // immediately persist the new account
        return true;
    }

    // AUTHENTICATION
    // Looks up the username and compares the given password to the stored one.
    // Returns the User object on success so the rest of the app has access to
    // the role and username. Returns null if the username doesn't exist or the
    // password doesn't match.
    public User login(String username, String password) {
        if (username == null || password == null) return null;
        String key  = username.trim().toLowerCase();
        User   user = users.get(key);
        if (user == null) return null;
        return password.equals(user.getPasswordHash()) ? user : null;
    }

    // Looks up an account by username — case-insensitive.
    // Returns null if no account with that name exists.
    public User getUser(String username) {
        if (username == null) return null;
        return users.get(username.trim().toLowerCase());
    }

    // Returns true if the username is already taken — used during registration
    public boolean usernameExists(String username) {
        if (username == null) return false;
        return users.containsKey(username.trim().toLowerCase());
    }

    // Returns the total number of registered accounts.
    // Shown in the Admin panel's User Summary display.
    public int getUserCount() {
        return users.size();
    }
}

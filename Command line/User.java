import java.io.Serializable;

// User represents a single account in the system (Requirement 11).
// It holds the username, password, and role for one person.
//
// There are three roles:
//   ADMIN — can do everything: look up words, save them, delete them,
//            view the transaction log, force-save storage, clear storage,
//            and see the user/system summary panel
//   USER  — can look up words and save, modify, and delete their entries,
//            but can't see the admin panel or the transaction log
//   GUEST — can search Wiktionary and see the results, but can't save
//            anything to storage
//
// Passwords are stored as plain text in users.txt. The class still has the
// method named getPasswordHash() just because that was the original name
// from when we used SHA-256, but now it just returns the plain password string.
//
// Implements Serializable so Java doesn't complain about it being stored in
// collections, though we don't actually use binary serialization anywhere.

public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    // The three roles used throughout the application
    public enum Role {
        ADMIN,
        USER,
        GUEST
    }

    private String username;     // the login name — stored lowercase
    private String passwordHash; // the password (plain text)
    private Role   role;         // what this user is allowed to do

    // Creates a user with all three required fields
    public User(String username, String passwordHash, Role role) {
        this.username     = username;
        this.passwordHash = passwordHash;
        this.role         = role;
    }

    // Getters — used throughout the GUI to check permissions and display the username
    public String getUsername()     { return username; }
    public String getPasswordHash() { return passwordHash; } // returns plain text password
    public Role   getRole()         { return role; }

    // Updates the password — not currently used in the UI but kept for completeness
    public void setPasswordHash(String password) { this.passwordHash = password; }

    // Returns true if this user is an admin — used by MainFrame to decide
    // whether to show the Admin Panel tab
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    // Returns true if this user can save, modify, and delete word records.
    // Guests can't store data — they're read-only searchers.
    // This is checked in SearchPanel before enabling the Save button.
    public boolean canStoreData() {
        return role == Role.USER || role == Role.ADMIN;
    }

    // Returns true if this user is allowed to read the transaction log.
    // Only admins have this permission (Requirement 11).
    public boolean canReadLog() {
        return role == Role.ADMIN;
    }

    // Gives a short one-line description of the user, useful for debug output
    @Override
    public String toString() {
        return "User{username='" + username + "', role=" + role + "}";
    }
}

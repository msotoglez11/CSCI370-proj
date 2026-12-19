import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

// LoginGUI is the first window the user sees when the program starts.
// It handles three entry paths (Requirement 8 and 11):
//   1. Login — existing users type their username and password
//   2. Register — new users create an account through a pop-up form
//   3. Guest — anyone can skip login entirely and just search words,
//              but they can't save anything (read-only, Requirement 11)
//
// After a successful login or guest entry, the LoginGUI closes and
// the MainFrame window opens with the appropriate user loaded.

public class LoginGUI extends JFrame {

    // These three objects get passed in from Main and shared with every panel
    private DataStorage    storage;
    private TransactionLog log;
    private UserManager    userManager;

    // The two input fields and the red error message label
    private JTextField     usernameField;
    private JPasswordField passwordField;
    private JLabel         statusLabel;

    // Takes the three shared app objects — these get passed along to MainFrame
    // once login is successful so all panels can use them
    public LoginGUI(DataStorage storage, TransactionLog log, UserManager userManager) {
        this.storage     = storage;
        this.log         = log;
        this.userManager = userManager;
        buildUI();
    }

    // Builds the entire login window layout using GridBagLayout
    private void buildUI() {
        setTitle("Dictionary Data Management System — Login");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(420, 300);
        setLocationRelativeTo(null); // center the window on screen
        setResizable(false);

        // Main panel with padding around the edges
        JPanel mainPanel = new JPanel(new GridBagLayout());
        mainPanel.setBorder(BorderFactory.createEmptyBorder(20, 50, 20, 50));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets  = new Insets(6, 6, 6, 6);
        gbc.fill    = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        // Row 0: title label spanning both columns
        JLabel titleLabel = new JLabel("Dictionary Data Management System", SwingConstants.CENTER);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 15));
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        mainPanel.add(titleLabel, gbc);

        // Row 1: horizontal separator line under the title
        gbc.gridy = 1;
        mainPanel.add(new JSeparator(), gbc);

        // Row 2: username label + text field
        gbc.gridy = 2; gbc.gridwidth = 1; gbc.weightx = 0;
        mainPanel.add(new JLabel("Username:"), gbc);
        usernameField = new JTextField(16);
        gbc.gridx = 1; gbc.weightx = 1;
        mainPanel.add(usernameField, gbc);

        // Row 3: password label + password field (characters hidden)
        gbc.gridx = 0; gbc.gridy = 3; gbc.weightx = 0;
        mainPanel.add(new JLabel("Password:"), gbc);
        passwordField = new JPasswordField(16);
        gbc.gridx = 1; gbc.weightx = 1;
        mainPanel.add(passwordField, gbc);

        // Row 4: error message label (red text, shows on bad login)
        statusLabel = new JLabel(" ", SwingConstants.CENTER);
        statusLabel.setForeground(Color.RED);
        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        mainPanel.add(statusLabel, gbc);

        // Row 5: Login and Register buttons side by side
        JButton loginBtn    = new JButton("Login");
        JButton registerBtn = new JButton("Register");
        loginBtn.addActionListener(e -> handleLogin());
        registerBtn.addActionListener(e -> showRegisterDialog());
        JPanel btnRow = new JPanel(new GridLayout(1, 2, 8, 0));
        btnRow.add(loginBtn);
        btnRow.add(registerBtn);
        gbc.gridy = 5;
        mainPanel.add(btnRow, gbc);

        // Row 6: Guest button — lets anyone use the search without an account
        JButton guestBtn = new JButton("Continue as Guest (search only)");
        guestBtn.addActionListener(e -> openMainFrame(null));
        gbc.gridy = 6;
        mainPanel.add(guestBtn, gbc);

        // Pressing Enter in the password field triggers the login action
        passwordField.addActionListener(e -> handleLogin());

        add(mainPanel);
    }

    // Reads what the user typed in the username and password fields and
    // sends it to UserManager.login(). If the credentials are good,
    // we log the event and open the main window. If not, we show an error
    // and clear the password so they can try again.
    private void handleLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (username.isEmpty()) {
            statusLabel.setText("Please enter your username.");
            return;
        }

        User user = userManager.login(username, password);
        if (user != null) {
            // Log the successful login before opening the main window
            log.logTransaction("LOGIN", "username=" + username, username);
            openMainFrame(user);
        } else {
            // Wrong credentials — show error and let them try again
            statusLabel.setText("Invalid username or password. Try again.");
            passwordField.setText("");
        }
    }

    // Shows a dialog with four form fields for creating a new account.
    // We validate that the username and password aren't blank, that the
    // two password fields match, and that the username isn't already taken.
    // On success, the REGISTER action is logged and a confirmation dialog pops up.
    private void showRegisterDialog() {
        // Build the registration form fields
        JTextField     newUserField = new JTextField(16);
        JPasswordField newPassField = new JPasswordField(16);
        JPasswordField confirmField = new JPasswordField(16);
        String[]       roleOptions  = { "USER", "ADMIN" };
        JComboBox<String> roleBox   = new JComboBox<>(roleOptions);

        // Put the four fields into a 4x2 grid inside the dialog
        JPanel form = new JPanel(new GridLayout(4, 2, 6, 6));
        form.add(new JLabel("Username:"));         form.add(newUserField);
        form.add(new JLabel("Password:"));         form.add(newPassField);
        form.add(new JLabel("Confirm password:")); form.add(confirmField);
        form.add(new JLabel("Role:"));             form.add(roleBox);

        int choice = JOptionPane.showConfirmDialog(
                this, form, "Register New Account",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        // User cancelled — do nothing
        if (choice != JOptionPane.OK_OPTION) return;

        String newUsername = newUserField.getText().trim();
        String newPassword = new String(newPassField.getPassword());
        String confirm     = new String(confirmField.getPassword());
        User.Role role     = User.Role.valueOf((String) roleBox.getSelectedItem());

        // Validate both fields are filled in
        if (newUsername.isEmpty() || newPassword.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Username and password are required.", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        // Validate the two password fields match
        if (!newPassword.equals(confirm)) {
            JOptionPane.showMessageDialog(this,
                    "Passwords do not match.", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        boolean ok = userManager.register(newUsername, newPassword, role);
        if (ok) {
            log.logTransaction("REGISTER",
                    "username=" + newUsername + " role=" + role, "SYSTEM");
            JOptionPane.showMessageDialog(this,
                    "Account created! You can now log in as \"" + newUsername + "\".",
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this,
                    "Username \"" + newUsername + "\" is already taken. Choose another.",
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // Opens the main application window for the given user.
    // Passing null means guest mode. We hide this window first, then open the
    // main frame, then dispose this one so it's fully gone from memory.
    private void openMainFrame(User user) {
        this.setVisible(false);
        MainFrame main = new MainFrame(storage, log, userManager, user);
        main.setVisible(true);
        this.dispose();
    }
}
